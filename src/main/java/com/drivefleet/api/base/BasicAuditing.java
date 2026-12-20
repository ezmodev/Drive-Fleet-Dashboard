package com.drivefleet.api.base;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

@Setter
@Getter
@MappedSuperclass
@EntityListeners({AuditingEntityListener.class})
public class BasicAuditing<ID>{


    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID",nullable = false,updatable = false,insertable = false)
    private ID id;

    @CreatedBy
    @Column(name = "CREATED_BY")
    private Long createdBy;
    @CreatedDate
    @Column(name = "CREATION_DATE")
    private LocalDateTime createdDate;
    @LastModifiedBy
    @Column(name = "MODIFIED_BY")
    private Long modifiedBy;
    @LastModifiedDate
    @Column(name = "MODIFIED_DATE")
    private LocalDateTime modifiedDate;
}
