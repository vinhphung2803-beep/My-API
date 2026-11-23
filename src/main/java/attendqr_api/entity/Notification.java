package attendqr_api.entity;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "notifications")
public class Notification {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(name = "recipient_account_id", nullable = false)
    private Integer recipientAccountId;
    @Column(nullable = false, length = 40)
    private String type;
    @Column(nullable = false, length = 200)
    private String title;
    @Column(nullable = false, length = 1000)
    private String body;
    @Column(name = "ref_type", length = 30)
    private String refType;
    @Column(name = "ref_id")
    private Integer refId;
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;
    @Column(name = "read_at")
    private OffsetDateTime readAt;

    public Integer getId() { return id; }
    public Integer getRecipientAccountId() { return recipientAccountId; }
    public void setRecipientAccountId(Integer v) { recipientAccountId = v; }
    public String getType() { return type; }
    public void setType(String v) { type = v; }
    public String getTitle() { return title; }
    public void setTitle(String v) { title = v; }
    public String getBody() { return body; }
    public void setBody(String v) { body = v; }
    public String getRefType() { return refType; }
    public void setRefType(String v) { refType = v; }
    public Integer getRefId() { return refId; }
    public void setRefId(Integer v) { refId = v; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(OffsetDateTime v) { createdAt = v; }
    public OffsetDateTime getReadAt() { return readAt; }
    public void setReadAt(OffsetDateTime v) { readAt = v; }
}
