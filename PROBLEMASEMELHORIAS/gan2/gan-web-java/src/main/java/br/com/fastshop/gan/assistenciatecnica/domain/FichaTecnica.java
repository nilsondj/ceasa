package br.com.fastshop.gan.assistenciatecnica.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a um registro de {@code EATEC} (ou {@code EATEC_R}, quando arquivada) no legado —
 * ficha técnica de assistência (RMA). Ver
 * docs-claude/business-rules/10a-assistencia-tecnica-devolucao-fornecedor.md.
 *
 * <p><b>Simplificações deliberadas desta primeira versão:</b>
 * <ul>
 *   <li>Uma única tabela com o flag {@link #arquivada}, em vez das duas tabelas físicas
 *       {@code EATEC}/{@code EATEC_R} do legado — o "arquivamento" é uma mudança de estado, não
 *       uma migração de linha entre tabelas.</li>
 *   <li>Não modela {@code ASTATUS} (campo de texto livre, distinto de {@code AST_FICHA}) — a
 *       Fase 2 documentou uma inconsistência real entre os ramos Oracle/DBF do legado gravando
 *       valores diferentes ("1" vs "10") para a mesma ação; {@link StatusFicha} já é a fonte
 *       única de verdade aqui, evitando esse campo redundante e propenso a divergência.</li>
 *   <li>Doação (`ADOASAC`/`APROTDOA`), vínculo com {@code EFICHATR} (WMS) e os campos fiscais de
 *       devolução ao fornecedor (`PDEVCOMP`) não são modelados — ver README.</li>
 * </ul>
 */
@Entity
@Table(name = "ficha_tecnica")
@Getter
@Setter
@NoArgsConstructor
public class FichaTecnica {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Integer empresa;

    @Column(nullable = false, length = 6)
    private String filial;

    @Column(name = "codigo_produto", nullable = false, length = 14)
    private String codigoProduto;

    @Column(name = "numero_serie", nullable = false, length = 30)
    private String numeroSerie;

    @Enumerated(EnumType.STRING)
    @Column(name = "status_ficha", nullable = false, length = 40)
    private StatusFicha statusFicha = StatusFicha.VAZIO;

    /** EATEC.AFLAG — G (garantia), F (defeito de fábrica) ou E (demais), herdado do checklist de
     *  troca na criação automática. */
    @Column(length = 1)
    private String flag;

    /** EATEC.AMOTIVO — A (avaria), B (defeito funcional) ou C (reincidência). */
    @Column(length = 1)
    private String motivo;

    /** EATEC.ACLASS_TRI — classificação da triagem mais recente (0 = não triado). */
    @Column(name = "classificacao_triagem", nullable = false)
    private int classificacaoTriagem;

    /** EATEC.ACLASS_TR2 — classificação anterior à mais recente, congelada após a 1ª retriagem
     *  (ver nota de nomenclatura enganosa em {@code TriagemService}). */
    @Column(name = "classificacao_triagem_anterior")
    private Integer classificacaoTriagemAnterior;

    /** EATEC.DENTROREGR — "S"/"N"/vazio. */
    @Column(name = "dentro_regra", length = 1)
    private String dentroRegra;

    /** EATEC.ATRIAGEM — já foi triada ao menos uma vez. */
    @Column(nullable = false)
    private boolean triada;

    /** EATEC.ATRIAGEM2 — já ocorreu pelo menos uma retriagem (a partir daqui,
     *  {@link #classificacaoTriagemAnterior} fica congelado). */
    @Column(nullable = false)
    private boolean retriada;

    /** EATEC.ADOASAC — doação SAC pré-aprovada, herdada do checklist de troca; restringe a
     *  classificação de triagem à classe 1 (ver {@code TriagemService}). */
    @Column(name = "doacao_sac", nullable = false)
    private boolean doacaoSac;

    /** {@code true} quando a ficha está arquivada (equivalente a estar em {@code EATEC_R}) —
     *  ver nota de escopo na Javadoc da classe. */
    @Column(nullable = false)
    private boolean arquivada;

    @Column(name = "data_destino")
    private LocalDateTime dataDestino;

    /** {@code EATEC.ADEF4} — texto de defeito; usado por {@code FechamentoPedidoDevolucaoCompraService} (10a §9.3). */
    @Column(name = "texto_defeito", length = 200)
    private String textoDefeito;

    @Version
    private Long versao;
}
