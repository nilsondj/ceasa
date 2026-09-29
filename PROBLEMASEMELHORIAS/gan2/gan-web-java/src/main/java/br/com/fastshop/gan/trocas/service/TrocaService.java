package br.com.fastshop.gan.trocas.service;

import br.com.fastshop.gan.cadastros.domain.Empresa;
import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.trocas.domain.NumeroSerieTroca;
import br.com.fastshop.gan.trocas.domain.StatusFicha;
import br.com.fastshop.gan.trocas.domain.SubtipoTroca;
import br.com.fastshop.gan.trocas.domain.TipoFicha;
import br.com.fastshop.gan.trocas.domain.Troca;
import br.com.fastshop.gan.trocas.domain.TrocaItem;
import br.com.fastshop.gan.trocas.repository.NumeroSerieTrocaRepository;
import br.com.fastshop.gan.trocas.repository.TrocaItemRepository;
import br.com.fastshop.gan.trocas.repository.TrocaRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orquestra o núcleo do fluxo de ficha de troca/devolução/cancelamento — equivalente ao papel
 * de {@code MAIN}/{@code AcaoProc} em `trocas.prg`, mas dividido em operações explícitas em
 * vez de um único "checklist" de tela. Ver
 * docs-claude/business-rules/04a-nucleo-fluxo-trocas.md ("Visão geral do fluxo ponta a ponta").
 */
@Service
public class TrocaService {

    private final TrocaRepository trocaRepository;
    private final TrocaItemRepository itemRepository;
    private final NumeroSerieTrocaRepository serieRepository;
    private final RegraElegibilidadeService regraElegibilidadeService;
    private final SaldoDevolucaoService saldoDevolucaoService;

    public TrocaService(TrocaRepository trocaRepository, TrocaItemRepository itemRepository,
                         NumeroSerieTrocaRepository serieRepository,
                         RegraElegibilidadeService regraElegibilidadeService,
                         SaldoDevolucaoService saldoDevolucaoService) {
        this.trocaRepository = trocaRepository;
        this.itemRepository = itemRepository;
        this.serieRepository = serieRepository;
        this.regraElegibilidadeService = regraElegibilidadeService;
        this.saldoDevolucaoService = saldoDevolucaoService;
    }

    /** Abre uma nova ficha a partir da NF de venda original — equivalente ao passo 2 do fluxo
     *  (`PegaID("TROCAS")`, trocas.prg:15943). */
    @Transactional
    public Troca abrirFicha(Empresa empresa, String nfNumero, String nfSerie, String nfFilial,
                             LocalDate nfDataEmissao, LocalDate nfDataExpedicao, LocalDate nfDataEntrega,
                             String codigoCliente, SubtipoTroca subtipo, boolean notaFiscalFba) {
        Troca troca = new Troca();
        troca.setEmpresa(empresa);
        troca.setNfOrigemNumero(nfNumero);
        troca.setNfOrigemSerie(nfSerie);
        troca.setNfOrigemFilial(nfFilial);
        troca.setNfOrigemDataEmissao(nfDataEmissao);
        troca.setNfOrigemDataExpedicao(nfDataExpedicao);
        troca.setNfOrigemDataEntrega(nfDataEntrega);
        troca.setCodigoCliente(codigoCliente);
        troca.setTipo(subtipo.tipoFicha());
        troca.setSubtipo(subtipo);
        troca.setStatus(StatusFicha.EM_PROCESSO);
        troca.setNotaFiscalFba(notaFiscalFba);
        troca.setDataAbertura(LocalDateTime.now());
        return trocaRepository.save(troca);
    }

    /** Adiciona um item à ficha, validando o saldo ainda disponível de devolução contra
     *  {@link SaldoDevolucaoService} — equivalente ao trecho de {@code inic_ficha()}
     *  (trocas.prg:12843) que monta a lista de itens elegíveis. */
    @Transactional
    public TrocaItem adicionarItem(Troca troca, String codigoProduto, BigDecimal valorUnitario,
                                    BigDecimal quantidade, BigDecimal quantidadeOriginalNf) {
        garantirNaoFinalizada(troca);
        saldoDevolucaoService.validarQuantidadeDisponivel(troca.getNfOrigemNumero(), troca.getNfOrigemSerie(),
                troca.getNfOrigemFilial(), codigoProduto, quantidade, quantidadeOriginalNf);

        TrocaItem item = new TrocaItem();
        item.setTroca(troca);
        item.setCodigoProdutoOriginal(codigoProduto);
        item.setValorUnitarioOriginal(valorUnitario);
        item.setQuantidade(quantidade);
        troca.getItens().add(item);
        return itemRepository.save(item);
    }

    /** Captura o número de série do item devolvido, rejeitando duplicidade contra outra ficha
     *  ainda não finalizada — equivalente ao índice global {@code DCODPRO+DNRSERIE} do legado. */
    @Transactional
    public NumeroSerieTroca capturarNumeroSerie(Troca troca, String codigoProduto, String numeroSerie, String usuario) {
        garantirNaoFinalizada(troca);
        if (troca.getId() != null
                && serieRepository.existsAtivoEmOutraFicha(codigoProduto, numeroSerie, troca.getId())) {
            throw new RegraNegocioException(
                    "Número de série " + numeroSerie + " já está capturado em outra ficha de troca em andamento");
        }

        NumeroSerieTroca serie = new NumeroSerieTroca();
        serie.setTroca(troca);
        serie.setCodigoProduto(codigoProduto);
        serie.setNumeroSerie(numeroSerie);
        serie.setUsuario(usuario);
        serie.setDataCaptura(LocalDateTime.now());
        troca.getNumerosSerie().add(serie);
        return serieRepository.save(serie);
    }

    /**
     * Reavalia a elegibilidade da ficha (equivalente a {@code tr_regra_troca()}) e grava o
     * novo status. O subtipo {@link SubtipoTroca#DEVOLUCAO_NO_ATO_ENTREGA} tem aprovação
     * implícita automática, sem passar pela avaliação (trocas.prg:4036-4059) — replicado
     * exatamente aqui.
     */
    @Transactional
    public Troca avaliar(Troca troca, ContextoAvaliacao contexto) {
        garantirNaoFinalizada(troca);

        if (troca.getSubtipo() == SubtipoTroca.DEVOLUCAO_NO_ATO_ENTREGA) {
            troca.setStatus(StatusFicha.LIBERADA);
            troca.setAprovadoPor("DEVOLUCAO_NO_ATO");
            troca.setDataAprovacao(LocalDateTime.now());
            troca.setDataUltimaAlteracao(LocalDateTime.now());
            return trocaRepository.save(troca);
        }

        long diasBase = calcularDiasBase(troca);
        ResultadoElegibilidade resultado = regraElegibilidadeService.avaliar(troca, diasBase, contexto);
        troca.setStatus(resultado.status());
        troca.setMotivoBloqueio(resultado.motivoBloqueio());
        troca.setDataUltimaAlteracao(LocalDateTime.now());
        return trocaRepository.save(troca);
    }

    /** Marca a ficha como finalizada (RPROC:=.T., RFLAG:="F") — equivalente ao fim de
     *  {@code montaMov()} (trocas.prg:5933-5950). */
    @Transactional
    public Troca finalizar(Troca troca) {
        garantirNaoFinalizada(troca);
        troca.setStatus(StatusFicha.FINALIZADA);
        troca.setProcessoFinalizado(true);
        troca.setDataUltimaAlteracao(LocalDateTime.now());
        return trocaRepository.save(troca);
    }

    /** {@code diasbase} de {@code trocas.prg:14602,14891,15883}: data de entrega efetiva, senão
     *  data de saída/expedição, senão data de emissão da NF — o primeiro valor preenchido. */
    long calcularDiasBase(Troca troca) {
        LocalDate referencia = troca.getNfOrigemDataEntrega() != null ? troca.getNfOrigemDataEntrega()
                : troca.getNfOrigemDataExpedicao() != null ? troca.getNfOrigemDataExpedicao()
                : troca.getNfOrigemDataEmissao();
        if (referencia == null) {
            throw new RegraNegocioException("Ficha sem nenhuma data de referência da NF de origem (emissão/expedição/entrega)");
        }
        return ChronoUnit.DAYS.between(referencia, LocalDate.now());
    }

    private void garantirNaoFinalizada(Troca troca) {
        if (troca.isProcessoFinalizado()) {
            throw new RegraNegocioException("Ficha informada já está efetivada!");
        }
    }

    /**
     * Busca e adiciona o item na mesma transação — {@link #adicionarItem} acessa
     * {@code troca.getItens()}, uma associação {@code @OneToMany(mappedBy = "troca")} LAZY; se a
     * busca da ficha rodar numa transação separada da adição do item (como acontecia em
     * {@code TrocaController.adicionarItem} antes desta correção), a entidade chega desanexada e
     * o Hibernate lança {@code LazyInitializationException} — bug real confirmado por auditoria
     * dedicada, mesmo padrão já corrigido em {@code ReservaEstoqueService#liberarPorId}.
     */
    @Transactional
    public TrocaItem adicionarItemPorId(Long trocaId, String codigoProduto, BigDecimal valorUnitario,
                                         BigDecimal quantidade, BigDecimal quantidadeOriginalNf) {
        return adicionarItem(buscarOuFalhar(trocaId), codigoProduto, valorUnitario, quantidade, quantidadeOriginalNf);
    }

    /** Mesmo cuidado de {@link #adicionarItemPorId} — {@link #capturarNumeroSerie} acessa
     *  {@code troca.getNumerosSerie()}, também {@code @OneToMany} LAZY. */
    @Transactional
    public NumeroSerieTroca capturarNumeroSeriePorId(Long trocaId, String codigoProduto, String numeroSerie,
                                                       String usuario) {
        return capturarNumeroSerie(buscarOuFalhar(trocaId), codigoProduto, numeroSerie, usuario);
    }

    private Troca buscarOuFalhar(Long id) {
        return trocaRepository.findById(id)
                .orElseThrow(() -> new RegraNegocioException("Ficha de troca não encontrada: " + id));
    }
}
