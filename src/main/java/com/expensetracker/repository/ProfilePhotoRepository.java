package com.expensetracker.repository;

import com.expensetracker.entity.ProfilePhoto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProfilePhotoRepository extends JpaRepository<ProfilePhoto, Integer> {

    /** 1 when the user has a photo, else 0, without reading the photo bytes. */
    @Query("select count(p) from ProfilePhoto p where p.userId = :userId and p.photo is not null")
    long countWithPhoto(@Param("userId") Integer userId);
}
