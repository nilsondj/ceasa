package br.com.fastshop.gan.parametros.domain;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a um registro de {@code SPARAMTO} no legado — parâmetros da filial, um registro por
 * {@code PEMP+PFILIAL}. Ver docs-claude/data-model/10-precos-frete-parametros.md e
 * docs-claude/business-rules/08a-parametros-sparamto.md.
 *
 * <p><b>Simplificação deliberada desta primeira versão</b>: modela só os campos usados pelo
 * gerador de identificadores/rotação de série ({@code PNF}, {@code PNF_E}, {@code PNF_B},
 * {@code PDOCINT}, {@code PNFCE}, {@code PSERIE}, {@code PSERIENFE}) — os campos de fechamento
 * contábil/estoque, configuração de PDV/impressoras e os contadores de cupom (`PCUPON1..9`) ficam
 * fora, ver README. {@code PCONG}/{@code PNFEMIT} (travamento de spool de impressão) não são
 * modelados: a Fase 2 confirmou que a rotina que os escrevia ({@code congela.prg}) está
 * desativada em produção (código morto), então não há comportamento ativo para portar.
 */
@Entity
@Table(name = "parametro_filial", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"empresa", "filial"})
})
@Getter
@Setter
@NoArgsConstructor
public class ParametroFilial {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Integer empresa;

    @Column(nullable = false, length = 6)
    private String filial;

    /** SPARAMTO.PNF — contador legado de nota fiscal. */
    @Column(nullable = false)
    private long pnf;

    /** SPARAMTO.PNF_E — contador legado de NF de serviço. */
    @Column(name = "pnf_e", nullable = false)
    private long pnfE;

    /** SPARAMTO.PNF_B (ou PNF quando filial "55") — contador legado de NFS2. */
    @Column(name = "pnf_b", nullable = false)
    private long pnfB;

    /** SPARAMTO.PDOCINT — contador legado de documento interno. */
    @Column(nullable = false)
    private long pdocint;

    /** SPARAMTO.PNFCE — contador legado de NFC-e. */
    @Column(nullable = false)
    private long pnfce;

    /** Campo exato de {@code SPARAMTO} não confirmado pela Fase 2 (ver {@link TipoDocumentoId#DOCNAOFISCAL}). */
    @Column(name = "pnf_dnf", nullable = false)
    private long pnfDocNaoFiscal;

    /** Campo exato de {@code SPARAMTO} não confirmado pela Fase 2 (ver {@link TipoDocumentoId#MOVFIN_MF}). */
    @Column(name = "pnf_mf", nullable = false)
    private long pnfMovFinMf;

    /** SPARAMTO.PSERIE — série fiscal corrente da NOTAFISCAL. */
    @Column(nullable = false, length = 4)
    private String pserie;

    /** SPARAMTO.PSERIENFE — série usada no XML da NFe (acompanha {@link #pserie}). */
    @Column(name = "pserienfe", nullable = false, length = 4)
    private String pserienfe;

    /** SPARAMTO.PSERIE_DNF — série para documento não fiscal (XF). Ver {@code SerieFiscalService}
     *  (módulo Fiscal Saída, docs-claude/business-rules/02a-emissao-nfe-venda.md, "Série"). */
    @Column(name = "pserie_dnf", length = 4)
    private String pserieDocNaoFiscal;

    /** SPARAMTO.PSERIE_MF — série para movimento financeiro (MF). */
    @Column(name = "pserie_mf", length = 4)
    private String pserieMovFin;

    /** SPARAMTO.PSERIE_SAT. */
    @Column(name = "pserie_sat", length = 4)
    private String pserieSat;

    /** SPARAMTO.PSERIE_NFC. */
    @Column(name = "pserie_nfc", length = 4)
    private String pserieNfc;

    /** SPARAMTO.PSERIE_CT — série de cancelamento/troca. */
    @Column(name = "pserie_ct", length = 4)
    private String pserieCancelamentoTroca;

    public long getContador(TipoDocumentoId tipo) {
        return switch (tipo) {
            case NOTAFISCAL -> pnf;
            case NFSERVICO -> pnfE;
            case NFS2 -> pnfB;
            case DOCINT -> pdocint;
            case NFCE -> pnfce;
            case DOCNAOFISCAL -> pnfDocNaoFiscal;
            case MOVFIN_MF -> pnfMovFinMf;
        };
    }

    public void setContador(TipoDocumentoId tipo, long valor) {
        switch (tipo) {
            case NOTAFISCAL -> pnf = valor;
            case NFSERVICO -> pnfE = valor;
            case NFS2 -> pnfB = valor;
            case DOCINT -> pdocint = valor;
            case NFCE -> pnfce = valor;
            case DOCNAOFISCAL -> pnfDocNaoFiscal = valor;
            case MOVFIN_MF -> pnfMovFinMf = valor;
            default -> throw new RegraNegocioException("Tipo de documento sem contador legado: " + tipo);
        }
    }
}
