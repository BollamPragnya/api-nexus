package com.apinexus.server.auth;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "accounts")
class Account {
    enum Role { SUPER_ADMIN, ORGANIZATION_ADMIN, WORKSPACE_ADMIN, DEVELOPER, QA_ENGINEER, VIEWER }

    @Id UUID id = UUID.randomUUID();
    String email;
    String displayName;
    String passwordHash;
    @Enumerated(EnumType.STRING) Role role = Role.VIEWER;
    boolean active;
    @org.hibernate.annotations.JdbcTypeCode(java.sql.Types.CHAR)
    @Column(length = 64) String activationHash;
    Instant activationUntil;
}
