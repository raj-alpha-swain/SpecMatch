package com.specmatch.core.user;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    /** Tenant-safe lookup: a user from another organization is simply "not found". */
    Optional<User> findByIdAndOrganizationId(Long id, Long organizationId);

    @Query("""
            select u from User u
            where u.organization.id = :organizationId
              and (:role is null or u.role = :role)
              and (:search is null
                   or lower(u.fullName) like lower(concat('%', :search, '%'))
                   or lower(u.email) like lower(concat('%', :search, '%')))
            """)
    Page<User> search(@Param("organizationId") Long organizationId,
                      @Param("role") UserRole role,
                      @Param("search") String search,
                      Pageable pageable);
}
