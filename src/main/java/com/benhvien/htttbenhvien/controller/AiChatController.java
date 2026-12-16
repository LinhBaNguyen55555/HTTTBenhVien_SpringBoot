package com.benhvien.htttbenhvien.controller;

import com.benhvien.htttbenhvien.service.GeminiChatService;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
public class AiChatController {
    public record Request(String message,List<GeminiChatService.Turn> history) {}
    private final GeminiChatService service;
    AiChatController(GeminiChatService service) { this.service=service; }

    @PostMapping("/AiChat/SendMessage")
    Map<String,Object> send(@RequestBody Request request) {
        if(request.message()==null || request.message().isBlank() || request.message().length()>4000)
            return Map.of("success",false,"reply","Nội dung tin nhắn không hợp lệ.");
        return Map.of("success",true,"reply",service.reply(request.message(),request.history()));
    }
}
