package br.com.fastshop.gan.parametros.celular.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Contador técnico equivalente a {@code pegaid("ftabcel")} — gera {@code CCODPLA} de {@link
 * PrecoCelular}, um identificador de sequência sem significado de negócio. Ver
 * {@code GeradorCodigoPlanoTecnicoService}.
 */
@Entity
@Table(name = "sequencia_tecnica_ftabcel")
@Getter
@Setter
@NoArgsConstructor
public class SequenciaTecnicaFtabcel {

    @Id
    @Column(name = "codigo", length = 20)
    private String codigo = "ftabcel";

    @Column(name = "valor", nullable = false)
    private long valor;
}
