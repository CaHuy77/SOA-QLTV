
package qltv.resource;

import java.util.List;
import java.io.IOException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DigitalResourceService {

    private final DigitalResourceRepository repository;
    private final FileStorageService fileStorageService;

    public DigitalResourceService(
            DigitalResourceRepository repository,
            FileStorageService fileStorageService) {
        this.repository = repository;
        this.fileStorageService = fileStorageService;
    }

    public List<DigitalResource> getAllResources() {
        return repository.findByActiveTrueOrderByUploadedAtDesc();
    }

    public List<DigitalResource> searchResources(String keyword) {
        if (keyword == null || keyword.trim().isEmpty()) {
            return getAllResources();
        }

        return repository
                .findByActiveTrueAndTitleContainingIgnoreCaseOrderByUploadedAtDesc(
                        keyword.trim());
    }

    public long countResources() {
        return repository.countByActiveTrue();
    }

    @Transactional
    public DigitalResource save(DigitalResource resource) {
        return repository.save(resource);
    }
    public DigitalResource uploadResource(
            String title,
            String description,
            MultipartFile file) throws IOException {

        String fileName = fileStorageService.storeFile(file);

        DigitalResource resource = new DigitalResource();
        resource.setTitle(title);
        resource.setDescription(description);
        resource.setFilePath(fileName);

        String originalName = file.getOriginalFilename();
        String format = originalName.substring(
                originalName.lastIndexOf(".") + 1
        ).toUpperCase();

        resource.setFormat(format);
        resource.setActive(true);

        return repository.save(resource);
    }
    public DigitalResource getResourceById(Long id) {
        return repository.findById(id)
                .filter(DigitalResource::getActive)
                .orElseThrow(() ->
                        new IllegalArgumentException("Không tìm thấy tài liệu!"));
    }
}
