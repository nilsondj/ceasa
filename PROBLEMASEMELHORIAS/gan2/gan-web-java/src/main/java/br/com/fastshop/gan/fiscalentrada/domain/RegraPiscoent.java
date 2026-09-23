package br.com.fastshop.gan.fiscalentrada.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a um registro de {@code PISCOENT} no legado — parametrização de PIS/COFINS na
 * entrada de mercadorias, chave {@code CFOP+LINHA+PROD+TIPOMOV+SUFRAMA}. {@code linha}/
 * {@code produto}/{@code tipoMovimento} podem valer {@code "TT"} (curinga); {@code cfop} e
 * {@code suframa} nunca têm curinga. Ver {@code PisCofinsEntradaService} e
 * docs-claude/business-rules/10b-controle-st-nfse-piscofins-consignacao.md, seção 3.
 */
@Entity
@Table(name = "regra_piscoent", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"cfop", "linha", "produto", "tipo_movimento", "suframa"})
})
@Getter
@Setter
@NoArgsConstructor
public class RegraPiscoent {

    public static final String CURINGA = "TT";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 4)
    private String cfop;

    @Column(nullable = false, length = 10)
    private String linha;

    @Column(nullable = false, length = 14)
    private String produto;

    @Column(name = "tipo_movimento", nullable = false, length = 2)
    private String tipoMovimento;

    @Column(nullable = false)
    private boolean suframa;

    @Column(name = "cst_pis", nullable = false, length = 2)
    private String cstPis;

    @Column(name = "aliquota_pis", nullable = false, precision = 7, scale = 4)
    private BigDecimal aliquotaPis;

    @Column(name = "cst_cofins", nullable = false, length = 2)
    private String cstCofins;

    @Column(name = "aliquota_cofins", nullable = false, precision = 7, scale = 4)
    private BigDecimal aliquotaCofins;
}
