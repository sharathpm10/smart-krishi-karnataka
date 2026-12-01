package com.smartkrishi.user;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByPhone(String phone);

    boolean existsByPhone(String phone);

    boolean existsByEmailIgnoreCase(String email);

    long countByRole(Role role);

    long countByStatus(UserStatus status);

    @Query("""
            select u from User u left join fetch u.district
            where (:role is null or u.role = :role) and (:status is null or u.status = :status)
            order by u.createdAt desc
            """)
    List<User> search(Role role, UserStatus status);
}
