package com.marun.hotel.persistence;

import com.marun.hotel.domain.identity.Role;
import com.marun.hotel.domain.identity.RoleAssignment;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleAssignmentRepository extends JpaRepository<RoleAssignment, UUID> {

    List<RoleAssignment> findByUserId(UUID userId);

    long countByRole(Role role);
}
