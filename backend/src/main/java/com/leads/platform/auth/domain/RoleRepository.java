package com.leads.platform.auth.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RoleRepository {
    List<Role> findAll();
    Optional<Role> findById(UUID id);
    Role insert(Role role);
    void update(Role role);
    void deleteById(UUID id);
    List<RoleModulePermission> findPermissionsByRoleId(UUID roleId);
    void savePermissions(UUID roleId, List<RoleModulePermission> permissions);
}
