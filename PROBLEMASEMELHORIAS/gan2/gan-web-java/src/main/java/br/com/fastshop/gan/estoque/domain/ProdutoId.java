package br.com.fastshop.gan.estoque.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Chave composta de {@link Produto}, equivalente à ordem 1 de MAT no legado:
 * {@code MFAB + MCOD}. Ver
 * docs-claude/data-model/05-catalogo-produtos-cadastros-tecnicos.md#mat
 * (nome físico da tabela no Oracle: {@code ECADMAT}).
 */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class ProdutoId implements Serializable {

    @Column(name = "fabricante", nullable = false, length = 2)
    private String fabricante;

    @Column(name = "codigo", nullable = false, length = 12)
    private String codigo;

    /** Equivalente a MAT.SKU (MFAB+MCOD concatenados, 14 posições). */
    public String getSku() {
        return fabricante + codigo;
    }
}
