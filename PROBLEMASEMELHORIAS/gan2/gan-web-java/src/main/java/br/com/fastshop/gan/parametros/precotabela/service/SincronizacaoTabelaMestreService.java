package br.com.fastshop.gan.parametros.precotabela.service;

import br.com.fastshop.gan.parametros.precotabela.domain.ContextoRecalculoPreco;
import br.com.fastshop.gan.parametros.precotabela.domain.TabelaPrecoItem;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import org.springframework.stereotype.Service;

/**
 * Sincroniza a tabela e-commerce (92) a partir da tabela mestre (96), e replica para 71/58/FI/PS —
 * equivalente a {@code confmatpr.prg}. Ver
 * docs-claude/business-rules/08b-tabela-preco-celular.md, seção "confmatpr.prg".
 *
 * <p><b>Fora desta versão</b> (ver README): o passo (b) do legado — cópia adicional para
 * {@code BNUM=92, BFILIAL=71/63} (variando a *filial* dentro da própria tabela 92, um segundo eixo
 * de replicação que coexiste com o de BNUM usado aqui) — a própria Fase 2 marca esse passo como
 * "parece redundante/sobreposto" com o passo (c) e recomenda confirmação de negócio antes de
 * portar (`confmatpr.prg:151-173`); replicado aqui apenas o passo (c), inequívoco. Também fora: a
 * exclusão de produtos com prefixo de serviço (régua {@code _servicos}) — filtrada pelo chamador
 * antes de invocar este serviço, não repetida aqui.
 */
@Service
public class SincronizacaoTabelaMestreService {

    /** {@code aTroca := {"71","58","FI","PS"}} (`gertb_mp.prg:686`) — lista hardcoded no legado. */
    private static final List<String> TABELAS_REPLICADAS = List.of("71", "58", "FI", "PS");
    private static final String TABELA_ECOMMERCE = "92";
    private static final String FILIAL_PADRAO = "00";

    private final RecalculoPrecoService recalculoPrecoService;

    public SincronizacaoTabelaMestreService(RecalculoPrecoService recalculoPrecoService) {
        this.recalculoPrecoService = recalculoPrecoService;
    }

    /**
     * @param itemMestre96    registro da tabela 96/00 (fonte)
     * @param itemEcommerce92 registro correspondente em 92/00, se já existir
     * @param resolvedorContexto fornece o {@link ContextoRecalculoPreco} já resolvido para cada
     *        {@code BNUM} de destino (92, e cada uma de {@link #TABELAS_REPLICADAS}) — comissão e
     *        alíquotas variam por tabela (ver {@code RegraComissaoTabelaPrecoService})
     * @return a lista de itens que precisam ser persistidos (92 alterado/criado + réplicas),
     *         vazia se nada mudou (nenhum dos 6 campos-gatilho divergiu)
     */
    public List<TabelaPrecoItem> sincronizarProduto(TabelaPrecoItem itemMestre96, Optional<TabelaPrecoItem> itemEcommerce92,
                                                      Function<String, ContextoRecalculoPreco> resolvedorContexto) {
        TabelaPrecoItem alvo92 = itemEcommerce92.orElseGet(() -> criarCopia(itemMestre96, TABELA_ECOMMERCE, FILIAL_PADRAO));
        boolean alterou = itemEcommerce92.isEmpty() || camposGatilhoDivergem(itemMestre96, alvo92);
        if (!alterou) {
            return List.of();
        }
        if (itemEcommerce92.isPresent()) {
            copiarCamposGatilho(itemMestre96, alvo92);
        }
        recalculoPrecoService.recalcular(alvo92, resolvedorContexto.apply(TABELA_ECOMMERCE));

        List<TabelaPrecoItem> resultado = new ArrayList<>();
        resultado.add(alvo92);
        for (String bnumDestino : TABELAS_REPLICADAS) {
            TabelaPrecoItem replica = criarCopia(alvo92, bnumDestino, FILIAL_PADRAO);
            recalculoPrecoService.recalcular(replica, resolvedorContexto.apply(bnumDestino));
            resultado.add(replica);
        }
        return resultado;
    }

    /** Os 6 campos-gatilho de {@code confmatpr.prg:92-117}. */
    private boolean camposGatilhoDivergem(TabelaPrecoItem origem, TabelaPrecoItem destino) {
        return !Objects.equals(origem.getPrecoEtiqueta(), destino.getPrecoEtiqueta())
                || !Objects.equals(origem.getPrecoPromocional(), destino.getPrecoPromocional())
                || !Objects.equals(origem.getVigenciaInicio(), destino.getVigenciaInicio())
                || !Objects.equals(origem.getVigenciaFim(), destino.getVigenciaFim())
                || !Objects.equals(origem.getCondicaoPagamento(), destino.getCondicaoPagamento())
                || !Objects.equals(origem.getCondPagtoPromocao(), destino.getCondPagtoPromocao());
    }

    private void copiarCamposGatilho(TabelaPrecoItem origem, TabelaPrecoItem destino) {
        destino.setPrecoEtiqueta(origem.getPrecoEtiqueta());
        destino.setPrecoPromocional(origem.getPrecoPromocional());
        destino.setVigenciaInicio(origem.getVigenciaInicio());
        destino.setVigenciaFim(origem.getVigenciaFim());
        destino.setCondicaoPagamento(origem.getCondicaoPagamento());
        destino.setCondPagtoPromocao(origem.getCondPagtoPromocao());
    }

    private TabelaPrecoItem criarCopia(TabelaPrecoItem origem, String bnumDestino, String bfilialDestino) {
        TabelaPrecoItem copia = new TabelaPrecoItem();
        copia.setBnum(bnumDestino);
        copia.setBfilial(bfilialDestino);
        copia.setBcod(origem.getBcod());
        copia.setServico(origem.isServico());
        copia.setPrecoEtiqueta(origem.getPrecoEtiqueta());
        copia.setPrecoCalculado(origem.getPrecoCalculado());
        copia.setPrecoPromocional(origem.getPrecoPromocional());
        copia.setCondicaoPagamento(origem.getCondicaoPagamento());
        copia.setCondPagtoPromocao(origem.getCondPagtoPromocao());
        copia.setValorJurosPromocao(origem.getValorJurosPromocao());
        copia.setVigenciaInicio(origem.getVigenciaInicio());
        copia.setVigenciaFim(origem.getVigenciaFim());
        copia.setUsuarioUltimaAlteracao("Sys.");
        copia.setDataUltimaAlteracao(LocalDateTime.now());
        return copia;
    }
}
