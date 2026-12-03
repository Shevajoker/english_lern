package org.od.ing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Entity
@Table(name = "word")
@Getter
@Setter
@NoArgsConstructor
public class Word {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "list_id", nullable = false)
    private UUID listId;

    @Column(name = "en", nullable = false)
    private String en;

    @Column(name = "hot_weight", nullable = false)
    private int hotWeight;
}