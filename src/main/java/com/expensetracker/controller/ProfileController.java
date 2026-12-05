package com.expensetracker.controller;

import com.expensetracker.dto.ProfileRequest;
import com.expensetracker.dto.ProfileResponse;
import com.expensetracker.security.AuthenticatedUser;
import com.expensetracker.security.TokenUtil;
import com.expensetracker.service.ProfileService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/profile")
public class ProfileController {

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping
    public ProfileResponse get(@AuthenticationPrincipal AuthenticatedUser me) {
        return profileService.get(me.userId());
    }

    @PutMapping
    public ProfileResponse update(@AuthenticationPrincipal AuthenticatedUser me,
                                  @Valid @RequestBody ProfileRequest request) {
        return profileService.update(me.userId(), request);
    }

    @PostMapping(value = "/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Void> uploadPhoto(@AuthenticationPrincipal AuthenticatedUser me,
                                            @RequestParam("file") MultipartFile file) {
        profileService.uploadPhoto(me.userId(), file);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    /**
     * The photo with an ETag: the browser keeps a copy and asks "changed?" each time; an unchanged photo
     * costs a tiny 304 reply instead of the whole image, and a new photo shows up immediately.
     */
    @GetMapping("/photo")
    public ResponseEntity<byte[]> getPhoto(@AuthenticationPrincipal AuthenticatedUser me, WebRequest request) {
        byte[] photo = profileService.getPhoto(me.userId());
        String etag = "\"" + TokenUtil.sha256Hex(photo).substring(0, 32) + "\"";
        if (request.checkNotModified(etag)) {
            return null;                                       // Spring has already written 304 Not Modified
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "private, no-cache")
                .eTag(etag)
                .contentType(imageType(photo))
                .body(photo);
    }

    /** The real image type from the first bytes (photos may be PNG, WebP or GIF, not only JPEG). */
    static MediaType imageType(byte[] b) {
        if (b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return MediaType.IMAGE_PNG;
        }
        if (b.length > 6 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F') {
            return MediaType.IMAGE_GIF;
        }
        if (b.length > 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return MediaType.parseMediaType("image/webp");
        }
        return MediaType.IMAGE_JPEG;
    }

    @DeleteMapping("/photo")
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePhoto(@AuthenticationPrincipal AuthenticatedUser me) {
        profileService.deletePhoto(me.userId());
    }
}
