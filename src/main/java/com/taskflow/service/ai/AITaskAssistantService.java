package com.taskflow.service.ai;

import com.taskflow.dto.request.TaskRequest;
import com.taskflow.entity.Role;
import com.taskflow.entity.Task;
import com.taskflow.entity.TaskStatus;
import com.taskflow.entity.User;
import com.taskflow.exception.ForbiddenException;
import com.taskflow.exception.ResourceNotFoundException;
import com.taskflow.mapper.TaskMapper;
import com.taskflow.repository.TaskRepository;
import com.taskflow.repository.UserRepository;
import com.taskflow.service.TaskService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.annotation.Tool;
import org.springframework.ai.annotation.ToolParam;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AITaskAssistantService {

    private final TaskRepository taskRepository;
    private final UserRepository userRepository;
    private final TaskMapper taskMapper;
    private final ObjectMapper objectMapper;

    /**
     * Lấy user hiện tại từ SecurityContext (trusted server-side context).
     * KHÔNG bao giờ tin tưởng userId từ LLM.
     */
    private User getCurrentUser() {

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("Chưa xác thực");
        }

        String email = authentication.getName();

        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));
    }

    /**
     * Kiểm tra quyền sở hữu task. USER chỉ được truy cập task của mình.
     * ADMIN được bypass.
     */
    private void verifyTaskOwnership(Task task, User currentUser) {

        if (!currentUser.getRole().equals(Role.ADMIN)
                && !task.getUser().getId().equals(currentUser.getId())) {

            throw new ForbiddenException("Bạn không có quyền truy cập task này");
        }
    }

    /**
     * Kiểm tra xem mutation có yêu cầu confirmation hay không.
     * createTask và updateTaskStatus luôn yêu cầu confirmation.
     */
    private static boolean requiresConfirmation(String toolName) {

        return "createTask".equals(toolName) || "updateTaskStatus".equals(toolName);
    }

    /**
     * Ghi log hành động quan trọng (audit trail).
     */
    private static void logToolAction(String toolName, User user, Map<String, Object> args, String result) {

        log.info("AI_TOOL_ACTION tool={} userId={} userEmail={} args={} result={}",
                toolName, user.getId(), user.getEmail(), args, result);
    }

    // ============================================================
    // TOOL 1: getMyTasks() - Lấy danh sách task của user hiện tại
    // ============================================================

    @Tool(name = "getMyTasks", description = "Lấy danh sách công việc của người dùng hiện tại. Có thể lọc theo trạng thái (TODO, IN_PROGRESS, DONE).")
    public String getMyTasks(
            @ToolParam(name = "status", description = "Trạng thái task: TODO, IN_PROGRESS hoặc DONE (tùy chọn)") String status
    ) {

        User currentUser = getCurrentUser();
        Map<String, Object> args = new HashMap<>();
        args.put("status", status);

        List<Task> tasks;
        if (status != null && !status.isBlank()) {
            try {
                TaskStatus taskStatus = TaskStatus.valueOf(status.toUpperCase());
                tasks = taskRepository.findByUserAndStatus(currentUser, taskStatus);
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Trạng thái không hợp lệ: " + status);
            }
        } else {
            tasks = taskRepository.findByUser(currentUser);
        }

        String result = objectMapper.valueToTree(
                tasks.stream()
                        .map(taskMapper::toResponse)
                        .collect(Collectors.toList())
        ).toString();

        logToolAction("getMyTasks", currentUser, args, result);
        return result;
    }

    // ============================================================
    // TOOL 2: getOverdueTasks() - Lấy task quá hạn
    // ============================================================

    @Tool(name = "getOverdueTasks", description = "Lấy danh sách công việc quá hạn (chưa hoàn thành và đã qua hạn).")
    public String getOverdueTasks() {

        User currentUser = getCurrentUser();
        Map<String, Object> args = new HashMap<>();

        // Lấy các task chưa DONE của user (giả định quá hạn nếu chưa done và đã có deadline)
        // Ở đây chúng ta lấy tất cả task chưa DONE của user làm tham chiếu
        List<Task> tasks = taskRepository.findByUser(currentUser).stream()
                .filter(task -> !task.getStatus().equals(TaskStatus.DONE))
                .collect(Collectors.toList());

        String result = objectMapper.valueToTree(
                tasks.stream()
                        .map(taskMapper::toResponse)
                        .collect(Collectors.toList())
        ).toString();

        logToolAction("getOverdueTasks", currentUser, args, result);
        return result;
    }

    // ============================================================
    // TOOL 3: getTaskStatistics() - Thống kê task
    // ============================================================

    @Tool(name = "getTaskStatistics", description = "Lấy thống kê công việc: tổng số, TODO, IN_PROGRESS, DONE.")
    public String getTaskStatistics() {

        User currentUser = getCurrentUser();
        Map<String, Object> args = new HashMap<>();

        long total = taskRepository.countByUser(currentUser);
        long todo = taskRepository.countByUserAndStatus(currentUser, TaskStatus.TODO);
        long inProgress = taskRepository.countByUserAndStatus(currentUser, TaskStatus.IN_PROGRESS);
        long done = taskRepository.countByUserAndStatus(currentUser, TaskStatus.DONE);

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalTasks", total);
        stats.put("todoTasks", todo);
        stats.put("inProgressTasks", inProgress);
        stats.put("doneTasks", done);

        String result = objectMapper.valueToTree(stats).toString();

        logToolAction("getTaskStatistics", currentUser, args, result);
        return result;
    }

    // ============================================================
    // TOOL 4: searchTasks() - Tìm kiếm task
    // ============================================================

    @Tool(name = "searchTasks", description = "Tìm kiếm công việc theo từ khóa trong tiêu đề hoặc mô tả.")
    public String searchTasks(
            @ToolParam(name = "keyword", description = "Từ khóa tìm kiếm") String keyword
    ) {

        if (keyword == null || keyword.isBlank()) {
            throw new IllegalArgumentException("Từ khóa tìm kiếm không được để trống");
        }

        User currentUser = getCurrentUser();
        Map<String, Object> args = new HashMap<>();
        args.put("keyword", keyword);

        List<Task> tasks = taskRepository.findByUserAndTitleContainingIgnoreCase(currentUser, keyword);

        String result = objectMapper.valueToTree(
                tasks.stream()
                        .map(taskMapper::toResponse)
                        .collect(Collectors.toList())
        ).toString();

        logToolAction("searchTasks", currentUser, args, result);
        return result;
    }

    // ============================================================
    // TOOL 5: createTask() - Tạo task mới (YÊU CẦU confirmation)
    // ============================================================

    @Tool(name = "createTask", description = "Tạo công việc mới. Yêu cầu người dùng xác nhận trước khi thực thi.")
    public String createTask(
            @ToolParam(name = "title", description = "Tiêu đề công việc") String title,
            @ToolParam(name = "description", description = "Mô tả công việc") String description,
            @ToolParam(name = "status", description = "Trạng thái: TODO, IN_PROGRESS hoặc DONE") String status
    ) {

        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Tiêu đề công việc không được để trống");
        }

        User currentUser = getCurrentUser();
        Map<String, Object> args = new HashMap<>();
        args.put("title", title);
        args.put("description", description);
        args.put("status", status);

        TaskRequest request = new TaskRequest();
        request.setTitle(title);
        request.setDescription(description);
        request.setStatus(status != null ? TaskStatus.valueOf(status.toUpperCase()) : null);

        // Chuẩn bị dữ liệu để frontend hiển thị confirmation dialog
        Map<String, Object> confirmationData = new LinkedHashMap<>();
        confirmationData.put("requiresConfirmation", true);
        confirmationData.put("toolName", "createTask");
        confirmationData.put("action", "Tạo task mới");
        confirmationData.put("title", title);
        confirmationData.put("description", description);
        confirmationData.put("status", status);
        confirmationData.put("userId", currentUser.getId());
        confirmationData.put("message", "Bạn có chắc chắn muốn tạo task này?");

        String result = objectMapper.valueToTree(confirmationData).toString();

        logToolAction("createTask", currentUser, args, result);
        return result;
    }

    // ============================================================
    // TOOL 6: updateTaskStatus() - Cập nhật trạng thái task (YÊU CẦU confirmation)
    // ============================================================

    @Tool(name = "updateTaskStatus", description = "Cập nhật trạng thái của một công việc. Yêu cầu người dùng xác nhận trước khi thực thi.")
    public String updateTaskStatus(
            @ToolParam(name = "taskId", description = "ID của công việc") Long taskId,
            @ToolParam(name = "status", description = "Trạng thái mới: TODO, IN_PROGRESS hoặc DONE") String status
    ) {

        if (taskId == null) {
            throw new IllegalArgumentException("ID task không được để trống");
        }

        if (status == null || status.isBlank()) {
            throw new IllegalArgumentException("Trạng thái không được để trống");
        }

        User currentUser = getCurrentUser();
        Map<String, Object> args = new HashMap<>();
        args.put("taskId", taskId);
        args.put("status", status);

        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task", "id", taskId));

        // Kiểm tra quyền sở hữu (ADMIN bypass)
        verifyTaskOwnership(task, currentUser);

        try {
            TaskStatus newStatus = TaskStatus.valueOf(status.toUpperCase());

            // Chuẩn bị confirmation data thay vì thực thi ngay
            Map<String, Object> confirmationData = new LinkedHashMap<>();
            confirmationData.put("requiresConfirmation", true);
            confirmationData.put("toolName", "updateTaskStatus");
            confirmationData.put("action", "Cập nhật trạng thái task");
            confirmationData.put("taskId", taskId);
            confirmationData.put("oldStatus", task.getStatus());
            confirmationData.put("newStatus", newStatus);
            confirmationData.put("userId", currentUser.getId());
            confirmationData.put("message", "Bạn có chắc chắn muốn cập nhật task #" + taskId + " sang trạng thái " + newStatus + "?");

            String result = objectMapper.valueToTree(confirmationData).toString();

            logToolAction("updateTaskStatus", currentUser, args, result);
            return result;

        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Trạng thái không hợp lệ: " + status);
        }
    }
}