package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.repository.ChatDirectoryRepository;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

@Service
public class GeminiChatService {
    public record Part(String text) {}
    public record Turn(String role,List<Part> parts) {}
    private final ChatDirectoryRepository directory;
    private final RestClient client;
    private final String key,model;
    public GeminiChatService(ChatDirectoryRepository directory,@Value("${GEMINI_API_KEY:}") String key,
                             @Value("${GEMINI_MODEL:gemini-1.5-flash}") String model) {
        this.directory=directory; this.key=key; this.model=model;
        var factory=new JdkClientHttpRequestFactory();
        factory.setReadTimeout(Duration.ofSeconds(20));
        this.client=RestClient.builder().requestFactory(factory).baseUrl("https://generativelanguage.googleapis.com").build();
    }

    public String reply(String message,List<Turn> history) {
        String query = message.toLowerCase(Locale.ROOT);
        if (matches(query,"phí khám lâm sàng","phi kham lam sang","phí khám bệnh","phi kham benh"))
            return "Phí khám lâm sàng mặc định là **150.000 đồng**, thu một lần trong lượt khám. Xét nghiệm, dịch vụ và thuốc được tính riêng theo chỉ định.";
        if (matches(query,"trực","truc") && matches(query,"hôm nay","hom nay")) {
            var today = directory.schedules(true);
            return today.isEmpty() ? "Chưa có lịch trực bác sĩ được công bố cho hôm nay."
                    : "Lịch trực bác sĩ hôm nay:\n" + String.join("\n",today);
        }
        if (!key.isBlank()) {
            var turns=new ArrayList<Turn>();
            if(history!=null) {
                for(var item:history.subList(Math.max(0,history.size()-16),history.size())) {
                    if(item==null || item.parts()==null || item.parts().isEmpty()) continue;
                    var part=item.parts().getFirst();
                    if(part==null || part.text()==null || part.text().length()>8000) continue;
                    turns.add(new Turn("model".equals(item.role())?"model":"user",List.of(part)));
                }
            }
            turns.add(new Turn("user",List.of(new Part(message))));
            var system="Bạn là trợ lý FAQ VinhUniHospital. Chỉ trả lời thông tin về khoa, bác sĩ, lịch trực và hướng dẫn đặt lịch của bệnh viện. "
                    +"Không chẩn đoán hoặc kê đơn. Dữ liệu bệnh viện: "+String.join("\n",directory.departments())+"\n"
                    +String.join("\n",directory.doctors())+"\n"+String.join("\n",directory.schedules(false));
            var payload=Map.of("contents",turns,"systemInstruction",Map.of("parts",List.of(new Part(system))),
                    "generationConfig",Map.of("temperature",0.7,"maxOutputTokens",4000));
            for(int attempt=0;attempt<3;attempt++) {
                try {
                    var response=client.post().uri("/v1beta/models/{model}:generateContent",model).header("x-goog-api-key",key)
                            .contentType(org.springframework.http.MediaType.APPLICATION_JSON).body(payload).retrieve().body(JsonNode.class);
                    if(response!=null) {
                        String answer=response.at("/candidates/0/content/parts/0/text").asText("");
                        if(!answer.isBlank()) return answer;
                    }
                    break;
                } catch(HttpClientErrorException.TooManyRequests ex) {
                    if(attempt==2) break;
                    try { Thread.sleep(Duration.ofSeconds(2L << attempt)); }
                    catch(InterruptedException interrupted) { Thread.currentThread().interrupt(); break; }
                } catch(RestClientException ex) { break; }
            }
        }
        if(matches(query,"lịch trực","lich truc")) return "Lịch trực sắp tới:\n"+String.join("\n",directory.schedules(false));
        if(matches(query,"đặt lịch","dat lich","hẹn khám","hen kham","đăng ký","dang ky"))
            return "Chọn **Đặt lịch khám** và đăng nhập cổng bệnh nhân. Chọn **Đặt cho chính mình** hoặc **Đặt cho người thân**, kiểm tra thông tin người khám, chọn chuyên khoa, bác sĩ, ngày và khung giờ rồi xác nhận. Bạn có thể theo dõi trạng thái trong hồ sơ bệnh nhân.";
        if(matches(query,"cấp cứu","cap cuu","nguy kịch","tai nạn"))
            return "Khoa Cấp cứu tiếp nhận 24/7. Kíp trực phân loại mức độ ưu tiên khi tiếp nhận. Với lượt cấp cứu, bệnh viện thực hiện chỉ định ngay và tổng hợp chi phí để thanh toán sau tại quầy thu ngân.";
        if(matches(query,"bác sĩ","bac si","ai khám","ai kham")) return "Danh sách bác sĩ chuyên khoa:\n"+String.join("\n",directory.doctors());
        if(matches(query,"khoa","phòng")) return "Các khoa của bệnh viện:\n"+String.join("\n",directory.departments());
        return "Tôi có thể hỗ trợ tra cứu bác sĩ, chuyên khoa, lịch trực, hướng dẫn đặt lịch và thông tin tiếp nhận cấp cứu.";
    }

    private boolean matches(String value,String... words) {
        for(String word:words) if(value.contains(word)) return true;
        return false;
    }
}
