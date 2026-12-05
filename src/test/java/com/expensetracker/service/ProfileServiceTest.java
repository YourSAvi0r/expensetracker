package com.expensetracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.expensetracker.dto.ProfileRequest;
import com.expensetracker.dto.ProfileResponse;
import com.expensetracker.entity.User;
import com.expensetracker.entity.UserProfile;
import com.expensetracker.entity.enums.MenuStyle;
import com.expensetracker.entity.enums.ThemeMode;
import com.expensetracker.exception.ApiException;
import com.expensetracker.repository.ProfilePhotoRepository;
import com.expensetracker.repository.UserProfileRepository;
import com.expensetracker.repository.UserRepository;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class ProfileServiceTest {

    @Mock
    private UserRepository users;
    @Mock
    private UserProfileRepository profiles;
    @Mock
    private ProfilePhotoRepository photos;

    private ProfileService service;

    @BeforeEach
    void setUp() {
        service = new ProfileService(users, profiles, photos, new ObjectMapper());
    }

    @Test
    void updatesSignedInUserSettings() {
        User user = new User();
        user.setUserId(7);
        user.setFullName("Old Name");
        user.setUsername("tester");
        user.setEmail("old@example.com");
        UserProfile profile = new UserProfile();
        profile.setUser(user);
        when(users.findById(7)).thenReturn(Optional.of(user));
        when(users.existsByEmailIgnoreCaseAndUserIdNot("new@example.com", 7)).thenReturn(false);
        when(profiles.findById(7)).thenReturn(Optional.of(profile));

        ProfileResponse response = service.update(7, new ProfileRequest(
                "New Name", "new@example.com", new BigDecimal("500.00"),
                ThemeMode.dark, MenuStyle.mini, false,
                List.of("loan"), List.of("dash", "tx")));

        assertEquals("New Name", response.fullName());
        assertEquals("new@example.com", response.email());
        assertEquals(ThemeMode.dark, response.theme());
        assertEquals(MenuStyle.mini, response.menuStyle());
        assertEquals(List.of("loan"), response.menuHidden());
        verify(users).save(user);
        verify(profiles).save(profile);
    }

    @Test
    void rejectsDuplicateEmail() {
        User user = new User();
        user.setUserId(7);
        when(users.findById(7)).thenReturn(Optional.of(user));
        when(users.existsByEmailIgnoreCaseAndUserIdNot("used@example.com", 7)).thenReturn(true);

        ApiException error = assertThrows(ApiException.class, () -> service.update(
                7, new ProfileRequest("Tester", "used@example.com", BigDecimal.ZERO,
                        ThemeMode.light, MenuStyle.full, true, List.of(), List.of())));

        assertEquals(HttpStatus.CONFLICT, error.getStatus());
        verify(users, never()).save(user);
    }

    @Test
    void rejectsOversizedProfilePhoto() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "photo.jpg", "image/jpeg", new byte[5 * 1024 * 1024 + 1]);

        ApiException error = assertThrows(ApiException.class,
                () -> service.uploadPhoto(7, file));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        verify(profiles, never()).save(org.mockito.ArgumentMatchers.any(UserProfile.class));
    }

    @Test
    void rejectsNonImageProfilePhoto() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "photo.pdf", "application/pdf", new byte[]{1, 2, 3});

        ApiException error = assertThrows(ApiException.class,
                () -> service.uploadPhoto(7, file));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
    }
}
