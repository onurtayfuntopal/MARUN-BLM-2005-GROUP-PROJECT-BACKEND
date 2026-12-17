package com.marun.hotel.persistence;

import com.marun.hotel.domain.guest.Guest;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GuestRepository extends JpaRepository<Guest, UUID> {

    Optional<Guest> findByChainIdAndUserId(UUID chainId, UUID userId);

    @Query("SELECT g FROM Guest g WHERE g.chain.id = :chainId AND lower(g.email) = lower(:email) ORDER BY g.fullName")
    List<Guest> findByChainAndEmail(@Param("chainId") UUID chainId, @Param("email") String email);
}
