package attendqr_api.entity;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "holidays")
public class Holiday {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(name = "holiday_date", nullable = false)
    private LocalDate holidayDate;
    @Column(nullable = false, length = 150)
    private String name;
    @Column(nullable = false)
    private Boolean paid = true;

    public Integer getId() { return id; }
    public LocalDate getHolidayDate() { return holidayDate; }
    public void setHolidayDate(LocalDate v) { holidayDate = v; }
    public String getName() { return name; }
    public void setName(String v) { name = v; }
    public Boolean getPaid() { return paid; }
    public void setPaid(Boolean v) { paid = v; }
}
