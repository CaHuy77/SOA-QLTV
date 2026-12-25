
package qltv.resource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import java.io.IOException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
@Controller
public class DigitalResourceController {

    private final DigitalResourceService resourceService;
    @org.springframework.beans.factory.annotation.Value("${app.upload-dir}")
    private String uploadDir;

    public DigitalResourceController(DigitalResourceService resourceService) {
        this.resourceService = resourceService;
    }

    @GetMapping("/resources")
    public String resources(
            @RequestParam(required = false, defaultValue = "") String q,
            Model model) {

        model.addAttribute("view", "resources");
        model.addAttribute("title", "Tài liệu số");
        model.addAttribute("resources",
                resourceService.searchResources(q));
        model.addAttribute("keyword", q);
        model.addAttribute("totalResources",
                resourceService.countResources());

        return "index";
    }

@PostMapping("/resources/upload")
public String uploadResource(
        @RequestParam("title") String title,
        @RequestParam("description") String description,
        @RequestParam("file") MultipartFile file,
        RedirectAttributes redirectAttributes) {

    try {
        resourceService.uploadResource(title, description, file);

        redirectAttributes.addFlashAttribute(
                "successMessage", "Tải tài liệu lên thành công!");

    } catch (IOException | IllegalArgumentException e) {

        redirectAttributes.addFlashAttribute(
                "errorMessage", "Tải tài liệu thất bại: " + e.getMessage());
    }

    return "redirect:/resources";
}

@GetMapping("/resources/download/{id}")
public ResponseEntity<Resource> downloadResource(
        @org.springframework.web.bind.annotation.PathVariable Long id) {

    try {
        DigitalResource resource = resourceService.getResourceById(id);

        Path uploadPath = Paths.get(uploadDir)
                .toAbsolutePath()
                .normalize();

        Path filePath = uploadPath.resolve(resource.getFilePath())
                .normalize();

        if (!filePath.startsWith(uploadPath)) {
            return ResponseEntity.badRequest().build();
        }

        Resource file = new UrlResource(filePath.toUri());

        if (!file.exists() || !file.isReadable()) {
            return ResponseEntity.notFound().build();
        }

        String contentType = Files.probeContentType(filePath);

        if (contentType == null) {
            contentType = "application/octet-stream";
        }

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + file.getFilename() + "\"")
                .body(file);

    } catch (Exception e) {
        return ResponseEntity.notFound().build();
    }
}


}
