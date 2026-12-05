package com.expensetracker.service;

import com.expensetracker.dto.ProfileRequest;
import com.expensetracker.dto.ProfileResponse;
import com.expensetracker.entity.ProfilePhoto;
import com.expensetracker.entity.User;
import com.expensetracker.entity.UserProfile;
import com.expensetracker.exception.ApiException;
import com.expensetracker.repository.ProfilePhotoRepository;
import com.expensetracker.repository.UserProfileRepository;
import com.expensetracker.repository.UserRepository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ProfileService {

    private static final long MAX_PROFILE_PHOTO_SIZE = 5 * 1024 * 1024;

    private final UserRepository users;
    private final UserProfileRepository profiles;
    private final ProfilePhotoRepository photos;
    private final ObjectMapper objectMapper;

    public ProfileService(UserRepository users, UserProfileRepository profiles,
                          ProfilePhotoRepository photos, ObjectMapper objectMapper) {
        this.users = users;
        this.profiles = profiles;
        this.photos = photos;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public ProfileResponse get(Integer userId) {
        User user = findUser(userId);
        UserProfile profile = findOrCreateProfileSnapshot(user);
        return toResponse(user, profile);
    }

    @Transactional
    public ProfileResponse update(Integer userId, ProfileRequest request) {
        User user = findUser(userId);
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmailIgnoreCaseAndUserIdNot(email, userId)) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "That email is already registered.",
                    Map.of("email", "Choose a different email."));
        }

        user.setFullName(request.fullName().trim());
        user.setEmail(email);
        users.save(user);

        UserProfile profile = findOrCreateProfile(user);
        profile.setMinBalance(request.minBalance());
        profile.setTheme(request.theme());
        profile.setMenuStyle(request.menuStyle());
        profile.setMenuShowDesc(request.menuShowDesc());
        profile.setMenuHidden(toJson(request.menuHidden()));
        profile.setMenuOrder(toJson(request.menuOrder()));
        profiles.save(profile);
        return toResponse(user, profile);
    }

    @Transactional
    public void uploadPhoto(Integer userId, MultipartFile file) {
        if (file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a profile photo.");
        }
        if (file.getSize() > MAX_PROFILE_PHOTO_SIZE) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Profile photo must be 5 MB or smaller.");
        }
        String mime = file.getContentType();
        if (mime == null || !mime.startsWith("image/") || mime.contains("svg")) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Profile photo must be a JPEG, PNG, WebP or GIF image.");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Profile photo could not be read.");
        }
        User user = findUser(userId);
        findOrCreateProfile(user);                            // the row must exist before its photo column is set
        ProfilePhoto photo = photos.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Profile not found."));
        photo.setPhoto(bytes);
        photos.save(photo);
    }

    @Transactional(readOnly = true)
    public byte[] getPhoto(Integer userId) {
        ProfilePhoto photo = photos.findById(userId).orElse(null);
        if (photo == null || photo.getPhoto() == null || photo.getPhoto().length == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Profile photo not found.");
        }
        return photo.getPhoto();
    }

    @Transactional
    public void deletePhoto(Integer userId) {
        ProfilePhoto photo = photos.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "Profile not found."));
        photo.setPhoto(null);
        photos.save(photo);
    }

    private User findUser(Integer userId) {
        return users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED,
                        "Please log in to continue."));
    }

    private UserProfile findOrCreateProfile(User user) {
        return profiles.findById(user.getUserId()).orElseGet(() -> {
            UserProfile profile = new UserProfile();
            profile.setUser(user);
            return profiles.saveAndFlush(profile);
        });
    }

    private UserProfile findOrCreateProfileSnapshot(User user) {
        return profiles.findById(user.getUserId()).orElseGet(() -> new UserProfile());
    }

    private ProfileResponse toResponse(User user, UserProfile profile) {
        return new ProfileResponse(
                user.getFullName(),
                user.getUsername(),
                user.getEmail(),
                profile.getMinBalance(),
                profile.getTheme(),
                profile.getMenuStyle(),
                profile.getMenuShowDesc(),
                fromJson(profile.getMenuHidden()),
                fromJson(profile.getMenuOrder()),
                photos.countWithPhoto(user.getUserId()) > 0);
    }

    private String toJson(List<String> values) {
        if (values == null) {
            return "[]";
        }
        try {
            return objectMapper.writeValueAsString(values);
        } catch (RuntimeException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Menu settings are not valid.");
        }
    }

    private List<String> fromJson(String json) {
        if (json == null || json.trim().isEmpty()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {});
        } catch (RuntimeException ex) {
            return List.of();
        }
    }
}
