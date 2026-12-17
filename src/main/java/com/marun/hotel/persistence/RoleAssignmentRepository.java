package com.marun.hotel.persistence;

import com.marun.hotel.domain.identity.Role;
import com.marun.hotel.domain.identity.RoleAssignment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RoleAssignmentRepository extends JpaRepository<RoleAssignment, UUID> {

    List<RoleAssignment> findByUserId(UUID userId);

    /** Kapsam bilgisiyle birlikte (otel rolleri için otelin zinciri dahil); tek sorguda. */
    @Query("""
            SELECT ra FROM RoleAssignment ra
            LEFT JOIN FETCH ra.chain
            LEFT JOIN FETCH ra.hotel h
            LEFT JOIN FETCH h.chain
            WHERE ra.user.id = :userId
            """)
    List<RoleAssignment> findWithScopeByUserId(@Param("userId") UUID userId);

    @Query("""
            SELECT ra FROM RoleAssignment ra
            JOIN FETCH ra.user
            LEFT JOIN FETCH ra.chain
            LEFT JOIN FETCH ra.hotel h
            LEFT JOIN FETCH h.chain
            WHERE ra.id = :id
            """)
    Optional<RoleAssignment> findWithScopeById(@Param("id") UUID id);

    long countByRole(Role role);

    /**
     * Yönetim listesi: kapsamdaki personel atamaları. Zincir yöneticisi zincirdeki zincir ve otel rollerini, otel
     * müdürü otelindeki rolleri görür. Müşteri rolleri listelenmez.
     */
    @Query("""
            SELECT ra FROM RoleAssignment ra
            JOIN FETCH ra.user u
            LEFT JOIN FETCH ra.chain c
            LEFT JOIN FETCH ra.hotel h
            LEFT JOIN FETCH h.chain hc
            WHERE ra.role <> com.marun.hotel.domain.identity.Role.CUSTOMER
              AND (:all = true OR c.id IN :chainIds OR hc.id IN :chainIds OR h.id IN :hotelIds)
            ORDER BY u.email
            """)
    List<RoleAssignment> findStaffInScope(@Param("all") boolean all,
                                          @Param("chainIds") java.util.Collection<UUID> chainIds,
                                          @Param("hotelIds") java.util.Collection<UUID> hotelIds);

    /** Aktif hesaba sahip süper admin sayısı; son süper admini korumak için. */
    @Query("""
            SELECT count(DISTINCT ra.user.id) FROM RoleAssignment ra
            WHERE ra.role = com.marun.hotel.domain.identity.Role.SUPER_ADMIN
              AND ra.user.status = com.marun.hotel.domain.identity.AccountStatus.ACTIVE
            """)
    long countActiveSuperAdmins();
}
