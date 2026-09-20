package br.com.fastshop.gan.cadastros.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Chave composta de {@link Empresa}, equivalente à ordem 1 de GANEMP no legado:
 * {@code STR(GCOD,1) + GFILIAL}.
 */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class EmpresaId implements Serializable {

    @Column(name = "codigo", nullable = false)
    private Integer codigo;

    @Column(name = "filial", nullable = false, length = 6)
    private String filial;
}
