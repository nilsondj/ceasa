package br.com.fastshop.gan.diversos.celular.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code FOPECEL} — parametrização comercial de operadoras de celular. Só os campos
 * com uso confirmado no levantamento da Fase 2 foram modelados (validação de importação e cálculo
 * de markdown de comissão); os demais campos de comissão/margem do legado (`FCOMISPOS/PRE`,
 * `FVPCPOS/PRE`, `FADMFIX`, etc., vários com nomes truncados cujo significado exato não foi
 * confirmado por comentário) não são portados nesta versão. Ver
 * docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 6.
 */
@Entity
@Table(name = "operadora_celular")
@Getter
@Setter
@NoArgsConstructor
public class OperadoraCelular {

    /** {@code FOPER}. */
    @Id
    @Column(name = "codigo", length = 10)
    private String codigo;

    @Column(name = "ativa", nullable = false)
    private boolean ativa = true;

    /** {@code FMRGPOS} — margem pós-pago (percentual, ex. 12.50 = 12,5%). */
    @Column(name = "margem_pos_pago", nullable = false, precision = 7, scale = 2)
    private BigDecimal margemPosPago = BigDecimal.ZERO;

    public OperadoraCelular(String codigo, BigDecimal margemPosPago) {
        this.codigo = codigo;
        this.margemPosPago = margemPosPago;
    }
}
