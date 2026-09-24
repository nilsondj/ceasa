package br.com.fastshop.gan.fiscalsaida.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.fiscalsaida.domain.CanalEmissaoFiscal;
import br.com.fastshop.gan.fiscalsaida.domain.TipoDocumentoFiscal;
import br.com.fastshop.gan.parametros.domain.ParametroFilial;
import org.springframework.stereotype.Service;

/**
 * Série do documento fiscal por tipo — equivalente a {@code GetSerie()} (`ganlib2.prg:53677-53850+`).
 * Ver docs-claude/business-rules/02a-emissao-nfe-venda.md, seção "Série (GetSerie)".
 *
 * <p><b>Não confundir com {@code RotacaoSerieService}</b> (módulo Parâmetros, `GetNewSerie()`):
 * são duas funções distintas do legado com direções opostas. {@code RotacaoSerieService}
 * incrementa a série ao esgotar um contador (`"UN"→"U1"`, `"UM"→"UO"`, senão ASCII+1). Este
 * serviço replica {@code GetSerie()}, que **decrementa** a série quando o número já consultado
 * para a série corrente ultrapassa um limite (`"U1"→"UN"`, `"UO"→"UM"`, senão ASCII-1) — um
 * esquema de blocos de numeração que se esgotam e trocam automaticamente, na direção oposta.
 *
 * <p><b>Fora desta versão</b> (ver README): o gatilho exato de quando disparar
 * {@link #decrementarSerie} — a Fase 2 descreve que `GetSerie()` compara o "próximo número já
 * consultado" (via {@code ConsultaIdService}, já portado no módulo Parâmetros) contra um limite,
 * mas não confirma o valor exato desse limite nem a fonte (`[INFERÊNCIA]`, provável remanescente
 * de blocos de numeração pré-impressos/pré-autorizados). Os dois blocos de construção (seleção do
 * campo de série por tipo, e o algoritmo de decremento em si) estão implementados e testados; a
 * orquestração de quando chamar o decremento fica para quem integrar a aquisição completa de
 * número de NF, após confirmação do time fiscal.
 */
@Service
public class SerieFiscalService {

    /**
     * Seleciona o campo de série de {@link ParametroFilial} aplicável ao tipo de documento —
     * {@code PSERIE} (padrão), {@code PSERIE_DNF} (XF), {@code PSERIE_MF} (MF),
     * {@code PSERIE_CT} (cancelamento/troca) — {@code PSERIE_SAT}/{@code PSERIE_NFC} são
     * selecionados via {@link #serieParaCanal}, não por {@link TipoDocumentoFiscal}.
     */
    public String serieParaTipo(ParametroFilial parametro, TipoDocumentoFiscal tipo, boolean movimentoCancelamentoTroca) {
        if (movimentoCancelamentoTroca) {
            return parametro.getPserieCancelamentoTroca();
        }
        return switch (tipo) {
            case XF -> parametro.getPserieDocNaoFiscal();
            case MF -> parametro.getPserieMovFin();
            default -> parametro.getPserie();
        };
    }

    /** Série para os canais de cupom fiscal eletrônico ({@code PSERIE_SAT}/{@code PSERIE_NFC}). */
    public String serieParaCanal(ParametroFilial parametro, CanalEmissaoFiscal canal) {
        return switch (canal) {
            case SAT, MFE -> parametro.getPserieSat();
            case NFCE -> parametro.getPserieNfc();
            default -> parametro.getPserie();
        };
    }

    /**
     * Algoritmo de decremento de {@code GetSerie()} (`ganlib2.prg:53677-53850+`), replicado
     * literalmente — ver Javadoc da classe sobre o gatilho não confirmado.
     */
    public String decrementarSerie(String serieAtual) {
        if (serieAtual == null || serieAtual.isEmpty()) {
            throw new RegraNegocioException("Serie atual nao pode ser vazia");
        }
        if ("U1".equals(serieAtual)) {
            return "UN";
        }
        if ("UO".equals(serieAtual)) {
            return "UM";
        }
        String prefixo = serieAtual.substring(0, serieAtual.length() - 1);
        char ultimo = serieAtual.charAt(serieAtual.length() - 1);
        if (ultimo == 'A') {
            return prefixo + "9";
        }
        // Dígito >1 decrementa o dígito; caso contrário, decrementa o caractere via ASCII — a
        // mesma operação aritmética cobre ambos os casos literalmente descritos na Fase 2.
        return prefixo + (char) (ultimo - 1);
    }
}
