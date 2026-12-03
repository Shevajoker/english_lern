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
@Table(name = "translation")
@Getter
@Setter
@NoArgsConstructor
public class Translation {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "word_id", nullable = false)
    private UUID wordId;

    @Column(name = "ru", nullable = false)
    private String ru;
}