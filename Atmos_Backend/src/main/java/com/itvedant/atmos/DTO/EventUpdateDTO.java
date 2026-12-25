package com.itvedant.atmos.DTO;

import com.itvedant.atmos.Entity.Venue;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
public class EventUpdateDTO {
    private String title;
    private String description;
    private String imageUrl;
    private Integer energyLevel;
    private LocalDateTime dateTime;
    private Integer totalCapacity;
    private Venue venue;
    private Double price;
    private String category;
    private String tagline;
    private String ageLimit;
    private String dressCode;
    private String doorPolicy;
    private Boolean active;
    private String performerName;
    private String performerImage;
    private String performerBio;
    private String tourName;
}
