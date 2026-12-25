
package qltv.resource;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DigitalResourceRepository
        extends JpaRepository<DigitalResource, Long> {

    List<DigitalResource> findByActiveTrueOrderByUploadedAtDesc();
    long countByActiveTrue();

    List<DigitalResource> findByActiveTrueAndTitleContainingIgnoreCaseOrderByUploadedAtDesc(
            String title);
}
