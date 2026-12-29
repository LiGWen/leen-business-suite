package com.ligwen.suite.ai;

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

    public record Question(String question) {}

    @PostMapping("/support")
    public Answer support(Principal user, @RequestBody Question input) {
        return knowledge.support(user.getName(), input.question());
    }

    @PostMapping("/ask")
    public Answer ask(Principal user, @RequestBody Question input) {
        return questions.ask(user.getName(), input.question());
    }
}
