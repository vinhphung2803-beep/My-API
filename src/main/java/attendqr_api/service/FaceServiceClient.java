package attendqr_api.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;

/** Gọi Face Service bằng multipart/form-data. API key chỉ nằm ở server. */
@Component
public class FaceServiceClient {

    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE =
            new ParameterizedTypeReference<>() { };

    private final RestClient client;

    public FaceServiceClient(@Value("${face.service.url}") String url,
                             @Value("${face.service.api-key:}") String apiKey,
                             @Value("${face.service.timeout-seconds:60}") int timeoutSeconds) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(15));
        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        this.client = RestClient.builder()
                .baseUrl(url)
                .defaultHeader("X-API-Key", apiKey)
                .requestFactory(factory)
                .build();
    }

    public Map<String, Object> recognize(MultipartFile file) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", toResource(file));
        return post("/api/v1/recognize", body);
    }

    public Map<String, Object> enroll(String employeeCode, String displayName, MultipartFile file) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("employeeCode", employeeCode);
        if (displayName != null && !displayName.isBlank()) {
            body.add("displayName", displayName);
        }
        body.add("file", toResource(file));
        return post("/api/v1/enroll", body);
    }

    public void remove(String employeeCode) {
        try {
            client.delete().uri("/api/v1/employees/{code}", employeeCode).retrieve().toBodilessEntity();
        } catch (RestClientResponseException e) {
            throw toError(e);
        } catch (ResourceAccessException e) {
            throw unreachable(e);
        }
    }

    public Map<String, Object> gallery() {
        try {
            return client.get().uri("/api/v1/gallery").retrieve().body(MAP_TYPE);
        } catch (RestClientResponseException e) {
            throw toError(e);
        } catch (ResourceAccessException e) {
            throw unreachable(e);
        }
    }

    private Map<String, Object> post(String path, MultiValueMap<String, Object> body) {
        try {
            return client.post().uri(path)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .body(MAP_TYPE);
        } catch (RestClientResponseException e) {
            throw toError(e);
        } catch (ResourceAccessException e) {
            throw unreachable(e);
        }
    }

    private ByteArrayResource toResource(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vui lòng gửi kèm ảnh khuôn mặt.");
        }
        try {
            String name = file.getOriginalFilename() == null || file.getOriginalFilename().isBlank()
                    ? "frame.jpg" : file.getOriginalFilename();
            return new ByteArrayResource(file.getBytes()) {
                @Override
                public String getFilename() {
                    return name;
                }
            };
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Không đọc được ảnh tải lên.", e);
        }
    }

    @SuppressWarnings("unchecked")
    private ResponseStatusException toError(RestClientResponseException e) {
        int code = e.getStatusCode().value();
        String message = null;
        try {
            Map<String, Object> body = e.getResponseBodyAs(Map.class);
            if (body != null) {
                Object err = body.containsKey("error") ? body.get("error") : body.get("detail");
                if (err instanceof Map<?, ?> m && m.get("message") != null) {
                    message = String.valueOf(m.get("message"));
                }
            }
        } catch (RuntimeException ignored) {
            // không đọc được nội dung lỗi thì dùng thông báo mặc định
        }
        if (code == 400) {
            return new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    message != null ? message : "Ảnh không hợp lệ.", e);
        }
        if (code == 404) {
            return new ResponseStatusException(HttpStatus.NOT_FOUND,
                    message != null ? message : "Không tìm thấy dữ liệu khuôn mặt.", e);
        }
        if (code == 401 || code == 503) {
            return new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Face Service từ chối yêu cầu: kiểm tra FACE_API_KEY ở cả hai dịch vụ.", e);
        }
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Face Service gặp lỗi (HTTP " + code + ").", e);
    }

    private ResponseStatusException unreachable(ResourceAccessException e) {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Không kết nối được Face Service. Nếu dịch vụ vừa ngủ, hãy thử lại sau ít giây.", e);
    }
}
