
package com.example.revenuelens.repository;

import com.example.revenuelens.entity.Customer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CustomerRepository extends JpaRepository<Customer, Long> {

    List<Customer> findByBusinessId(Long businessId);

    List<Customer> findByBusinessIdAndBusinessOwnerEmail(
            Long businessId, String email);

    Optional<Customer> findByIdAndBusinessOwnerEmail(
            Long id, String email);

    Optional<Customer> findByBusinessIdAndExternalCustomerId(
            Long businessId, String externalCustomerId);

    Optional<Customer> findByBusinessIdAndExternalCustomerIdIgnoreCase(
            Long businessId, String externalCustomerId);

    List<Customer> findByBusinessIdAndNameIgnoreCase(
            Long businessId, String name);

    Optional<Customer> findByBusinessIdAndEmailIgnoreCase(
            Long businessId, String email);

    long countByBusinessId(Long businessId);
}
