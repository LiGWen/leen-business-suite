package com.ligwen.suite;

import java.security.Principal;
import java.util.Map;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
class SuiteApi {
    private final Workflow workflow;
    private final ObjectProvider<ChatModel> models;
    SuiteApi(Workflow workflow,ObjectProvider<ChatModel> models) { this.workflow=workflow; this.models=models; }

    @GetMapping("/state") Dashboard state(Principal user) { return workflow.dashboard(user.getName()); }
    @PostMapping("/actions") Row action(Principal user,@RequestBody Command command) {
        return workflow.execute(user.getName(),command);
    }

    record Question(String question) {}
    record Answer(String answer,String mode) {}
    @PostMapping("/ask") Answer ask(Principal user,@RequestBody Question input) {
        String q=input.question();
        if (q==null || q.isBlank() || q.length()>300) throw Command.invalid("请输入 1 至 300 字的问题");
        Map<String,Long> m=state(user).metrics();
        String summary="累计订单 %d 笔、订购 %d 件；报工 %d 件，待检 %d 件，合格 %d 件，不合格 %d 件；已发 %d 件，在库 %d 件；待维修 %d 项，可见待审批 %d 项。"
            .formatted(m.get("orders"),m.get("ordered"),m.get("produced"),m.get("produced")-m.get("passed")-m.get("rejected"),
                m.get("passed"),m.get("rejected"),m.get("shipped"),m.get("stock"),m.get("openRepairs"),m.get("pending"));
        var model=models.getIfAvailable();
        if (model!=null) {
            try {
                String answer=ChatClient.create(model).prompt()
                    .system("只依据以下当前可见的累计指标用中文回答。无法推断时说明缺少数据，勿编造明细或声称执行了操作。"+summary)
                    .user(q).call().content();
                if (answer!=null && !answer.isBlank()) return new Answer(answer,"spring-ai");
            } catch (RuntimeException unavailable) {
                return new Answer("模型服务暂不可用，以下为本地统计："+summary,"local");
            }
        }
        if (q.contains("良率") || q.contains("合格率")) {
            long inspected=m.get("passed")+m.get("rejected");
            return new Answer(inspected==0?"还没有已检批次。":"合格率 %.2f%%，按合格数 / 已检数计算。".formatted(100.0*m.get("passed")/inspected),"local");
        }
        if (q.contains("库存") || q.contains("出库")) return new Answer("库存 %d 件，累计出库 %d 件。待入库和隔离品不计入库存。".formatted(m.get("stock"),m.get("shipped")),"local");
        return new Answer(summary,"local");
    }
}

@RestControllerAdvice
class Errors {
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<?> known(ResponseStatusException ex) {
        return ResponseEntity.status(ex.getStatusCode()).body(Map.of("message",String.valueOf(ex.getReason())));
    }
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<?> malformed() { return ResponseEntity.badRequest().body(Map.of("message","请检查必填字段与数字格式，数量必须为整数")); }
}
