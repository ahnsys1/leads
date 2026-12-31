package com.leads.platform.auth.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ModuleRepository {
    List<AppModule> findAll();
    Optional<AppModule> findById(UUID id);
    AppModule insert(AppModule module);
    void grantFullAccessToAdmin(UUID moduleId);
    void deleteById(UUID id);
}
