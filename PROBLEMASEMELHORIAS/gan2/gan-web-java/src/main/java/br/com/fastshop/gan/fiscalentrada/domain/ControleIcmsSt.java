package br.com.fastshop.gan.fiscalentrada.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a um registro de {@code STCONTROLE} no legado — controle de recolhimento de ICMS
 * Substituição Tributária sobre nota de entrada, chave natural
 * {@code CNPJ+NF+DTEMISSAO+CODPROD}. Ver
 * docs-claude/business-rules/10b-controle-st-nfse-piscofins-consignacao.md, seção 1.
 *
 * <p><b>Comportamento preservado do legado, não um bug desta reescrita</b>: não existe estado
 * "pendente" persistido — a ausência de um registro é o único sinal de pendência
 * ({@code ControleIcmsStService#confirmarRecolhimento} só cria um registro quando o imposto está
 * sendo marcado como pago, exatamente como {@code relst.prg:2367-2370}). Ver decisão de design no
 * README antes de mudar esse comportamento em produção.
 */
@Entity
@Table(name = "controle_icms_st", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"cnpj_fornecedor", "numero_nota_fiscal", "data_emissao_nota", "codigo_produto"})
})
@Getter
@Setter
@NoArgsConstructor
public class ControleIcmsSt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "cnpj_fornecedor", nullable = false, length = 14)
    private String cnpjFornecedor;

    @Column(name = "numero_nota_fiscal", nullable = false, length = 10)
    private String numeroNotaFiscal;

    @Column(name = "data_emissao_nota", nullable = false)
    private LocalDate dataEmissaoNota;

    @Column(name = "codigo_produto", nullable = false, length = 14)
    private String codigoProduto;

    @Column(name = "valor_st", precision = 14, scale = 2)
    private BigDecimal valorSt;

    /** STCONTROLE.PAGO_ST. */
    @Column(nullable = false)
    private boolean pago;

    @Column(name = "data_pagamento")
    private LocalDate dataPagamento;

    /** STCONTROLE.OBSPGTO — no legado é um campo de largura fixa (usuário + hora); aqui já
     *  modelado como o texto final composto, sem a manipulação por posição de substring. */
    @Column(name = "observacao_pagamento", length = 100)
    private String observacaoPagamento;

    /** STCONTROLE.GARE — {@code true} após gerar a interface bancária (guia GARE-DR/GARE-ICMS). */
    @Column(name = "gare_gerada", nullable = false)
    private boolean gareGerada;

    /** STCONTROLE.FLAGCTB — uma vez {@code true}, o registro fica travado contra alteração de
     *  {@link #pago}/{@link #gareGerada} pela tela de confirmação (mesma regra do legado). */
    @Column(nullable = false)
    private boolean contabilizado;
}
