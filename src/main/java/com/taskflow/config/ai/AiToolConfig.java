package com.taskflow.config.ai;

import com.taskflow.service.ai.AITaskAssistantService;
import org.springframework.ai.annotation.Tool;
import org.springframework.ai.callback.ToolCallback;
import org.springframework.ai.callback.ToolCallbackFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AiToolConfig {

    /**
     * Đăng ký các tool AI từ AITaskAssistantService với Spring AI.
     * Mỗi method được annotate @Tool sẽ được biến thành một ToolCallback.
     */
    @Bean
    public ToolCallback getMyTasksTool(AITaskAssistantService service) {
        return ToolCallbackFactory.createToolCallback(service, "getMyTasks");
    }

    @Bean
    public ToolCallback getOverdueTasksTool(AITaskAssistantService service) {
        return ToolCallbackFactory.createToolCallback(service, "getOverdueTasks");
    }

    @Bean
    public ToolCallback getTaskStatisticsTool(AITaskAssistantService service) {
        return ToolCallbackFactory.createToolCallback(service, "getTaskStatistics");
    }

    @Bean
    public ToolCallback searchTasksTool(AITaskAssistantService service) {
        return ToolCallbackFactory.createToolCallback(service, "searchTasks");
    }

    @Bean
    public ToolCallback createTaskTool(AITaskAssistantService service) {
        return ToolCallbackFactory.createToolCallback(service, "createTask");
    }

    @Bean
    public ToolCallback updateTaskStatusTool(AITaskAssistantService service) {
        return ToolCallbackFactory.createToolCallback(service, "updateTaskStatus");
    }
}