package br.com.fastshop.gan.trocas.service;

import br.com.fastshop.gan.cadastros.domain.TipoPessoa;
import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.fiscalentrada.domain.NotaFiscalEntrada;
import br.com.fastshop.gan.fiscalentrada.domain.TipoDocumentoEntrada;
import br.com.fastshop.gan.fiscalentrada.repository.NotaFiscalEntradaRepository;
import br.com.fastshop.gan.parametros.domain.TipoDocumentoId;
import br.com.fastshop.gan.parametros.service.GeradorIdService;
import br.com.fastshop.gan.trocas.domain.RotaEmissaoDevolucao;
import br.com.fastshop.gan.trocas.domain.Troca;
import br.com.fastshop.gan.trocas.repository.TrocaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orquestra a emissão fiscal real da NF de devolução/entrada de uma ficha de Trocas —
 * equivalente ao papel de {@code montaMov()}/{@code verif_s2()} ao decidir e disparar a emissão.
 * Reaproveita os módulos Fiscal Saída ({@link RotaDevolucaoFiscalService}, via
 * {@code IsContribuinteService}) e Fiscal Entrada ({@link NotaFiscalEntrada}, {@link
 * TipoDocumentoEntrada}) agora disponíveis, em vez de deixar a emissão como lacuna. Ver
 * docs-claude/business-rules/04a-nucleo-fluxo-trocas.md, "Geração da NF de devolução/entrada".
 *
 * <p><b>Escopo desta primeira versão</b>: implementa só a rota
 * {@link RotaEmissaoDevolucao#NF_SERIE_2_SIMPLIFICADA} (cliente não contribuinte). A rota
 * {@link RotaEmissaoDevolucao#ENTRADA_FISCAL_COMPLETA} (`entradaPJ`, cliente PJ contribuinte)
 * exigiria replicar {@code prepara_nf()}/{@code entradaPJ()} (`trocas.prg:2384-2703,6048-9911`,
 * ~3.860 linhas de cálculo tributário item a item) — a própria Fase 2 marca essas rotinas como
 * "não lidas linha a linha" e recomenda levantamento dedicado antes de qualquer reimplementação;
 * não fabricada aqui. Ao encontrar essa rota, o método lança {@link RegraNegocioException}
 * explicando a lacuna em vez de silenciosamente pular a emissão.
 *
 * <p>Também fora de escopo: exceções por marca/categoria específica e a regra de financiamento
 * BNDES citadas no README do módulo Trocas — permanecem como decisão de negócio pendente.
 */
@Service
public class EmissaoFiscalDevolucaoService {

    private static final String MENSAGEM_TIPO_NAO_PREVISTO = "Tipo de NF nao previsto para devolucao !";
    private static final String MENSAGEM_ENTRADA_COMPLETA_NAO_IMPLEMENTADA =
            "Cliente PJ contribuinte: emissao de entrada fiscal completa (entradaPJ) ainda nao "
                    + "implementada nesta versao — replicar prepara_nf()/entradaPJ() exige "
                    + "levantamento dedicado (trocas.prg:2384-2703,6048-9911, ~3.860 linhas), nao "
                    + "confirmado pela Fase 2";
    private static final String MENSAGEM_PRECONDICAO_PENDENTE =
            "Nao e possivel emitir a NF de devolucao: ORM/validacao SEFAZ pendente";

    private final RotaDevolucaoFiscalService rotaDevolucaoFiscalService;
    private final MapeamentoTipoDocumentoDevolucaoService mapeamentoService;
    private final PreCondicaoEmissaoNfs2Service preCondicaoService;
    private final GeradorIdService geradorIdService;
    private final NotaFiscalEntradaRepository notaFiscalEntradaRepository;
    private final TrocaRepository trocaRepository;

    public EmissaoFiscalDevolucaoService(RotaDevolucaoFiscalService rotaDevolucaoFiscalService,
                                          MapeamentoTipoDocumentoDevolucaoService mapeamentoService,
                                          PreCondicaoEmissaoNfs2Service preCondicaoService,
                                          GeradorIdService geradorIdService,
                                          NotaFiscalEntradaRepository notaFiscalEntradaRepository,
                                          TrocaRepository trocaRepository) {
        this.rotaDevolucaoFiscalService = rotaDevolucaoFiscalService;
        this.mapeamentoService = mapeamentoService;
        this.preCondicaoService = preCondicaoService;
        this.geradorIdService = geradorIdService;
        this.notaFiscalEntradaRepository = notaFiscalEntradaRepository;
        this.trocaRepository = trocaRepository;
    }

    /**
     * @param tipoPessoaCliente, inscricaoEstadual, isentoIcms, modoPaf, operadorLogistico
     *        resolvidos pelo chamador a partir do cadastro do cliente (mesmos parâmetros de
     *        {@code IsContribuinteService})
     * @param ormExisteNaoCancelada, nfs2ValidadaSefazOuContingencia
     *        resolvidos pelo chamador — ver {@link PreCondicaoEmissaoNfs2Service}
     */
    @Transactional
    public NotaFiscalEntrada emitirNfS2(Troca troca, TipoPessoa tipoPessoaCliente, String inscricaoEstadual,
                                         boolean isentoIcms, boolean modoPaf, boolean operadorLogistico,
                                         boolean ormExisteNaoCancelada, boolean nfs2ValidadaSefazOuContingencia) {
        RotaEmissaoDevolucao rota = rotaDevolucaoFiscalService.determinar(
                tipoPessoaCliente, inscricaoEstadual, isentoIcms, modoPaf, operadorLogistico);
        if (rota == RotaEmissaoDevolucao.ENTRADA_FISCAL_COMPLETA) {
            throw new RegraNegocioException(MENSAGEM_ENTRADA_COMPLETA_NAO_IMPLEMENTADA);
        }

        if (troca.getTipoDocumentoOrigem() == null) {
            throw new RegraNegocioException("Ficha sem tipo de documento de origem registrado");
        }
        TipoDocumentoEntrada tipoDevolucao = mapeamentoService.mapear(troca.getTipoDocumentoOrigem())
                .orElseThrow(() -> new RegraNegocioException(MENSAGEM_TIPO_NAO_PREVISTO));

        if (!preCondicaoService.podeEmitir(ormExisteNaoCancelada, nfs2ValidadaSefazOuContingencia)) {
            throw new RegraNegocioException(MENSAGEM_PRECONDICAO_PENDENTE);
        }

        Integer empresaCodigo = troca.getEmpresa().getId().getCodigo();
        String empresaFilial = troca.getEmpresa().getId().getFilial();
        long documentoInterno = geradorIdService.gerarProximoId(TipoDocumentoId.DOCINT, empresaCodigo, empresaFilial);

        NotaFiscalEntrada nota = new NotaFiscalEntrada();
        nota.setEmpresa(empresaCodigo);
        nota.setFilial(empresaFilial);
        nota.setTipoDocumento(tipoDevolucao);
        nota.setDocumentoInterno(documentoInterno);
        nota.setDocumentoFaturamento(Long.valueOf(troca.getNfOrigemNumero()));
        nota.setSerieFaturamento(troca.getNfOrigemSerie());
        nota.setFilialFaturamento(troca.getNfOrigemFilial());
        nota.setFornecedorCodigo(troca.getCodigoCliente());
        nota.setEmitidaInternamente(true);
        NotaFiscalEntrada salva = notaFiscalEntradaRepository.save(nota);

        troca.setNotaFiscalEntradaId(salva.getId());
        trocaRepository.save(troca);

        return salva;
    }
}
