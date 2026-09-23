package br.com.fastshop.gan.parametros.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a um registro de {@code ECALEND} no legado — feriado com granularidade nacional/
 * estadual/municipal, consultado por {@code eh_feriado()}/{@code retorna_dia_util()}
 * (`ganlib2.prg:29414-29556`). Ver
 * docs-claude/business-rules/08d-natureza-operacao-calendario.md.
 *
 * <p>{@code uf} nulo = feriado nacional; {@code uf} preenchido e {@code cidadeCodigo} nulo =
 * feriado estadual; ambos preenchidos = feriado municipal. {@code ano} nulo = feriado recorrente
 * (repete todo ano no mesmo mês/dia); {@code ano} preenchido = feriado de uma data específica
 * (ex.: ponto facultativo de um ano só).
 */
@Entity
@Table(name = "feriado_regional")
@Getter
@Setter
@NoArgsConstructor
public class FeriadoRegional {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 2)
    private String uf;

    @Column(name = "cidade_codigo")
    private Integer cidadeCodigo;

    @Column(nullable = false)
    private int mes;

    @Column(nullable = false)
    private int dia;

    /** {@code null} = feriado recorrente (todo ano). */
    private Integer ano;

    @Column(length = 100)
    private String descricao;
}
