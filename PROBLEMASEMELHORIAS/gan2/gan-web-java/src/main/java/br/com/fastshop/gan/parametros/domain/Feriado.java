package br.com.fastshop.gan.parametros.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a um registro de {@code TFERIADO} no legado — feriado cadastrado, consultado pela
 * função {@code feriado()} (a mais chamada do sistema para "é feriado?"). Ver
 * docs-claude/business-rules/08d-natureza-operacao-calendario.md, seção "Feriados e Dia Útil".
 */
@Entity
@Table(name = "feriado")
@Getter
@Setter
@NoArgsConstructor
public class Feriado {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDate data;

    @Column(length = 100)
    private String descricao;

    public Feriado(LocalDate data, String descricao) {
        this.data = data;
        this.descricao = descricao;
    }
}
