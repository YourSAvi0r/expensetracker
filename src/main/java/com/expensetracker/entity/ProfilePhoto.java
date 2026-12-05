package com.expensetracker.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * The profile_photo column of user_profiles, mapped on its own. UserProfile deliberately does NOT map this
 * column, so reading settings or notifications never pulls a photo of up to 5 MB out of the database.
 * The row itself is always created through UserProfile; this entity only reads and updates the photo.
 */
@Entity
@Table(name = "user_profiles")
@Getter @Setter @NoArgsConstructor
public class ProfilePhoto {

    @Id
    @Column(name = "user_id")
    private Integer userId;

    @Column(name = "profile_photo", columnDefinition = "mediumblob")
    private byte[] photo;
}
