package com.platform.inventory.procurement;

import com.platform.inventory.common.persistence.BaseTimestampEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "suppliers")
public class Supplier extends BaseTimestampEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 32)
    private String code;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(name = "contact_email", length = 160)
    private String contactEmail;

    @Column(length = 40)
    private String phone;

    @Column(name = "default_lead_time_days", nullable = false)
    private int defaultLeadTimeDays;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    protected Supplier() {
    }

    public Supplier(String code, String name, String contactEmail, String phone, int defaultLeadTimeDays) {
        this.code = code;
        this.name = name;
        this.contactEmail = contactEmail;
        this.phone = phone;
        this.defaultLeadTimeDays = defaultLeadTimeDays;
        this.active = true;
    }

    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getContactEmail() {
        return contactEmail;
    }

    public void setContactEmail(String contactEmail) {
        this.contactEmail = contactEmail;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public int getDefaultLeadTimeDays() {
        return defaultLeadTimeDays;
    }

    public void setDefaultLeadTimeDays(int defaultLeadTimeDays) {
        this.defaultLeadTimeDays = defaultLeadTimeDays;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
