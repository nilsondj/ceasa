package br.com.fastshop.gan.comissoes.domain;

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
 * Corresponde a uma linha de {@code COMISSAO_MISTA_PERCENTUAL} no legado — percentual de comissão
 * por categoria de item, vigente num intervalo de datas, mais o percentual do acréscimo por
 * faturamento acima do teto (coluna {@code TETO_FAT}, reaproveitada como taxa percentual, não
 * valor monetário — ver ressalva de nomenclatura na Fase 2). Ver
 * docs-claude/business-rules/05b-comissao-regua-extrato.md, seção "Comissão Mista — regime
 * alternativo por cargo, com teto de faturamento".
 */
@Entity
@Table(name = "vigencia_comissao_mista")
@Getter
@Setter
@NoArgsConstructor
public class VigenciaComissaoMista {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "data_inicio", nullable = false)
    private LocalDate dataInicio;

    /** {@code null} = vigência em aberto (sem data-fim definida). */
    @Column(name = "data_fim")
    private LocalDate dataFim;

    @Column(name = "percentual_acessorio", nullable = false, precision = 7, scale = 4)
    private BigDecimal percentualAcessorio;

    @Column(name = "percentual_produto", nullable = false, precision = 7, scale = 4)
    private BigDecimal percentualProduto;

    @Column(name = "percentual_servico", nullable = false, precision = 7, scale = 4)
    private BigDecimal percentualServico;

    @Column(name = "percentual_habilitacao", nullable = false, precision = 7, scale = 4)
    private BigDecimal percentualHabilitacao;

    /** COMISSAO_MISTA_PERCENTUAL.TETO_FAT — percentual aplicado sobre o faturamento do ciclo que
     *  excede o teto do vendedor/região (ver {@code ComissaoMistaService#calcularAcrescimoTetoFaturamento}). */
    @Column(name = "percentual_excedente_teto", nullable = false, precision = 7, scale = 4)
    private BigDecimal percentualExcedenteTeto;
}
