package br.com.fastshop.gan.cadastros.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a SCADCID no sistema legado.
 * Ver docs-claude/data-model/06-cadastros-cliente-fornecedor-geografia.md#scadcid
 *
 * <p>Nota herdada da Fase 1: os campos {@code DCID}/{@code DCID2}/{@code DNOME} podem ser
 * redundantes no legado (nome com/sem acentuação) — aqui simplificados para um único
 * {@code nome}. Se a reconciliação de dados do legado precisar dos três, ajustar antes da
 * migração de dados real.
 */
@Entity
@Table(name = "cidade")
@Getter
@Setter
@NoArgsConstructor
public class Cidade {

    /** Código interno da cidade no GAN (SCADCID.DCOD). Preservado na migração para permitir
     *  reconciliação com dados legados — não é um identificador natural para o sistema novo. */
    @Id
    @Column(name = "codigo", nullable = false)
    private Long codigo;

    @Column(name = "nome", length = 120)
    private String nome;

    @Column(name = "uf", length = 2)
    private String uf;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "codigo_ibge")
    private MunicipioIbge municipioIbge;

    /** Alíquota de ICMS aplicável (SCADCID.DAL_ICM). Precisão não confirmada no legado —
     *  ver ressalva em docs-claude/data-model/06-cadastros-cliente-fornecedor-geografia.md. */
    @Column(name = "aliquota_icms", precision = 5, scale = 2)
    private BigDecimal aliquotaIcms;

    /** Alíquota de ISS aplicável (SCADCID.DAL_ISS). */
    @Column(name = "aliquota_iss", precision = 5, scale = 2)
    private BigDecimal aliquotaIss;
}
