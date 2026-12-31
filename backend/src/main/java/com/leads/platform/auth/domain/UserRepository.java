package com.leads.platform.auth.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository {
    List<UserAccount> findAll(String search);
    Optional<UserAccount> findById(UUID id);
    Optional<UserAccount> findByUsername(String username);
    UserAccount insert(UserAccount user);
    UserAccount update(UserAccount user);
    void updatePasswordHash(UUID id, String passwordHash);
    void replaceRoles(UUID userId, List<String> roleCodes);
    List<String> findRoleCodesByUserId(UUID userId);
    void deleteById(UUID id);
    List<UserAccount> findAllActive();
    List<UserAccount> findAllActive(String search);
}
