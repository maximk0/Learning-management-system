package edu.lms.users.entity;

import edu.lms.common.entity.BaseEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "profiles")
public class Profile extends BaseEntity {
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(length = 3000)
    private String bio;

    @Column(length = 500)
    private String avatarUrl;

    protected Profile() {}

    public Profile(User user) {
        this.user = user;
    }

    public User getUser() {
        return user;
    }

    public String getBio() {
        return bio;
    }

    public void setBio(String bio) {
        this.bio = bio;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public void setAvatarUrl(String avatarUrl) {
        this.avatarUrl = avatarUrl;
    }
}
