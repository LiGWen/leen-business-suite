package com.leen.suite.ai;

import com.leen.suite.kernel.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.security.Principal;
import org.springframework.web.bind.annotation.*;

/** 问数与知识问答使用不同的数据范围和模型开关。经办人只取自登录会话。 */
@RestController
@RequestMapping("/api")
public class AssistantController {

    private final BusinessQuestions questions;
    private final KnowledgeSupport knowledge;

    AssistantController(BusinessQuestions questions, KnowledgeSupport knowledge) {
        this.questions = questions;
        this.knowledge = knowledge;
    }

    public record Question(
        @NotBlank(message = "请输入问题") @Size(max = 300, message = "问题不能超过 300 字") String question
    ) {}

    @Operation("ai.support")
    @PostMapping("/support")
    public Answer support(Principal user, @Valid @RequestBody Question input) {
        com.leen.suite.kernel.AccessPolicy.requireAction(user.getName(), "support");
        return knowledge.support(user.getName(), input.question());
    }

    @Operation("ai.ask")
    @PostMapping("/ask")
    public Answer ask(Principal user, @Valid @RequestBody Question input) {
        com.leen.suite.kernel.AccessPolicy.requireAction(user.getName(), "ask");
        return questions.ask(user.getName(), input.question());
    }
}
