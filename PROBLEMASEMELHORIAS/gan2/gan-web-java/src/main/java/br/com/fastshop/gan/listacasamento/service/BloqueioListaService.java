package br.com.fastshop.gan.listacasamento.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.listacasamento.domain.ListaCasamento;
import br.com.fastshop.gan.listacasamento.domain.LogBloqueioLista;
import br.com.fastshop.gan.listacasamento.domain.StatusListaCasamento;
import br.com.fastshop.gan.listacasamento.repository.ListaCasamentoRepository;
import br.com.fastshop.gan.listacasamento.repository.LogBloqueioListaRepository;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bloqueio/desbloqueio de lista — equivalente a {@code LC_BLOQUEIO()} (`lcasam.prg:8640-8721`).
 * Ver docs-claude/business-rules/11a-lista-casamento-ciclo-vida.md, seção 9.
 *
 * <p>O espelho local ({@link ListaCasamento#isBloqueada()}/{@link ListaCasamento#getSituacao()})
 * só é gravado **depois** que a operação remota no serviço de Gestão de Créditos confirma
 * sucesso — mesma ordem do legado. {@link GestaoCreditosClient} não tem bean Spring registrado
 * nesta versão (sem implementação real do protocolo MQ) — por isso é recebido por parâmetro, não
 * injetado no construtor, evitando quebrar o carregamento do contexto da aplicação.
 */
@Service
public class BloqueioListaService {

    private final ListaCasamentoRepository listaCasamentoRepository;
    private final LogBloqueioListaRepository logBloqueioListaRepository;

    public BloqueioListaService(ListaCasamentoRepository listaCasamentoRepository,
                                 LogBloqueioListaRepository logBloqueioListaRepository) {
        this.listaCasamentoRepository = listaCasamentoRepository;
        this.logBloqueioListaRepository = logBloqueioListaRepository;
    }

    @Transactional
    public void bloquear(ListaCasamento lista, String motivo, String usuario, GestaoCreditosClient gestaoCreditosClient) {
        efetivar(lista, motivo, usuario, "BQ", true, StatusListaCasamento.BLOQUEADA, gestaoCreditosClient);
    }

    @Transactional
    public void desbloquear(ListaCasamento lista, String motivo, String usuario, GestaoCreditosClient gestaoCreditosClient) {
        efetivar(lista, motivo, usuario, "DQ", false, StatusListaCasamento.ATIVA, gestaoCreditosClient);
    }

    private void efetivar(ListaCasamento lista, String motivo, String usuario, String operacao,
                           boolean novoBloqueada, StatusListaCasamento novaSituacao,
                           GestaoCreditosClient gestaoCreditosClient) {
        if (motivo == null || motivo.isBlank()) {
            throw new RegraNegocioException("Motivo e obrigatorio");
        }
        if (novoBloqueada) {
            gestaoCreditosClient.bloquear(lista.getContaCredito(), motivo);
        } else {
            gestaoCreditosClient.desbloquear(lista.getContaCredito(), motivo);
        }

        LocalDateTime agora = LocalDateTime.now();
        logBloqueioListaRepository.save(new LogBloqueioLista(lista.getId(), operacao, agora, usuario, motivo));

        lista.setBloqueada(novoBloqueada);
        lista.setSituacao(novaSituacao);
        listaCasamentoRepository.save(lista);
    }
}
