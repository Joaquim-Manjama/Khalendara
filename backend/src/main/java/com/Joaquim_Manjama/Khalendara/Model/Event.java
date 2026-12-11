package com.Joaquim_Manjama.Khalendara.Model;

import com.Joaquim_Manjama.Khalendara.Enums.EventCategory;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Table(name="events")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class Event {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(nullable = false, length=500)
    private String title;

    @Column(nullable = false, length=500)
    private String description;

    @Column(nullable = false, length=500)
    private String location;

    private LocalDate date;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private Boolean allDay;

    private LocalTime startTime;

    private LocalTime endTime;

    @Enumerated(EnumType.STRING)
    private EventCategory eventCategory;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "calImport_id")
    private CalImport calImport;
}
