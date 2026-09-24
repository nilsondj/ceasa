package br.com.fastshop.gan.parametros.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code FRETES}/{@code TFRETES} — cabeçalho da fatura de frete a pagar à
 * transportadora (opção "MANUAL", {@code trans1_1}). Ver {@code FechamentoFaturaFreteService}/
 * {@code RateioFreteService}/{@code GeracaoTituloFreteService} e
 * docs-claude/business-rules/08c-frete-agendamento-entrega.md, seção 2.
 *
 * <p><b>Deliberadamente fora desta versão</b>: as demais opções do menu `TRANS1` (automática,
 * fatura de carreteiros, entrada automática, integração TMS — `trans1_2` a `trans1_5`), a
 * validação de CT-e contra `FR_CTE`/`E_NF_NFE` e o bloqueio PPM767 de CNPJ do tomador, a
 * sincronização com romaneio (`TFRETROM`), o registro de Livro Fiscal (`Reg_NF_Ent_LF`) e a
 * contabilização em si (`CONTAB_PRE`/`contabiliza`, que exigiria um módulo contábil não modelado
 * nesta reescrita) — ver README.
 */
@Entity
@Table(name = "fatura_frete_transportadora")
@Getter
@Setter
@NoArgsConstructor
public class FaturaFreteTransportadora {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "empresa", nullable = false)
    private Integer empresa;

    @Column(name = "filial", nullable = false, length = 2)
    private String filial;

    /** {@code TFCODT}. */
    @Column(name = "codigo_transportadora", nullable = false, length = 6)
    private String codigoTransportadora;

    /** {@code TFFAT}. */
    @Column(name = "numero_fatura", nullable = false)
    private Long numeroFatura;

    /** {@code TFSERIE}. */
    @Column(name = "serie", nullable = false, length = 2)
    private String serie;

    @Column(name = "tipo_frete", length = 10)
    private String tipoFrete;

    /** {@code TFVENC}. */
    @Column(name = "data_vencimento")
    private LocalDate dataVencimento;

    /** {@code TFEMISS}. */
    @Column(name = "data_emissao")
    private LocalDate dataEmissao;

    /** {@code TFQTDC}. */
    @Column(name = "quantidade_conhecimentos")
    private Integer quantidadeConhecimentos;

    /** {@code TFVLRFAT}. */
    @Column(name = "valor_fatura", precision = 13, scale = 2)
    private BigDecimal valorFatura;

    /** {@code TFTCTP} — título a pagar já gerado; fatura efetivada, só permite consulta/reabertura pontual. */
    @Column(name = "titulo_gerado", nullable = false)
    private boolean tituloGerado;

    /** {@code TFFLAGCTB}. */
    @Column(name = "contabilizado", nullable = false)
    private boolean contabilizado;

    @Column(name = "usuario", length = 10)
    private String usuario;
}
