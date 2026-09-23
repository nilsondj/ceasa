package br.com.fastshop.gan.parametros.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Simula, por tipo de documento + filial, uma {@code SEQUENCE} nativa do Oracle
 * ({@code SQ_<TABELA>_<FILIAL>}) — o mecanismo "novo" de numeração para o qual o legado está
 * migrando. Ver docs-claude/business-rules/08a-parametros-sparamto.md.
 *
 * <p><b>Simplificação deliberada</b>: o Oracle real dá atomicidade de graça via {@code NEXTVAL};
 * aqui a atomicidade equivalente vem de lock pessimista de linha via JPA
 * ({@code ParametroFilialRepository}/{@code ContadorSequenciaRepository}, ver
 * {@code GeradorIdService}) — suficiente para o propósito de prova de conceito desta reescrita,
 * não uma sequence de banco de verdade.
 */
@Entity
@Table(name = "contador_sequencia", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"tipo", "filial"})
})
@Getter
@Setter
@NoArgsConstructor
public class ContadorSequencia {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoDocumentoId tipo;

    @Column(nullable = false, length = 6)
    private String filial;

    @Column(nullable = false)
    private long valor;

    public ContadorSequencia(TipoDocumentoId tipo, String filial) {
        this.tipo = tipo;
        this.filial = filial;
        this.valor = 0;
    }
}
