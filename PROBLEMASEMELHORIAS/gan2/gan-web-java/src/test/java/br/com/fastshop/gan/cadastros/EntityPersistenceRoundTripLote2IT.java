package br.com.fastshop.gan.cadastros;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain.PedidoDevolucaoCompra;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.repository.PedidoDevolucaoCompraRepository;
import br.com.fastshop.gan.assistenciatecnica.domain.FichaTecnica;
import br.com.fastshop.gan.assistenciatecnica.domain.StatusFicha;
import br.com.fastshop.gan.assistenciatecnica.repository.FichaTecnicaRepository;
import br.com.fastshop.gan.cadastros.domain.LogAlteracaoCliente;
import br.com.fastshop.gan.cadastros.repository.LogAlteracaoClienteRepository;
import br.com.fastshop.gan.comissoes.domain.ReguaValor;
import br.com.fastshop.gan.comissoes.repository.ReguaValorRepository;
import br.com.fastshop.gan.diversos.fabricante.domain.Fabricante;
import br.com.fastshop.gan.diversos.fabricante.repository.FabricanteRepository;
import br.com.fastshop.gan.financeiro.domain.LiberacaoCredito;
import br.com.fastshop.gan.financeiro.repository.LiberacaoCreditoRepository;
import br.com.fastshop.gan.fiscalsaida.domain.NotaFiscalSaida;
import br.com.fastshop.gan.fiscalsaida.domain.TipoDocumentoFiscal;
import br.com.fastshop.gan.fiscalsaida.repository.NotaFiscalSaidaRepository;
import br.com.fastshop.gan.listacasamento.homologacao.domain.FichaHomologacao;
import br.com.fastshop.gan.listacasamento.homologacao.repository.FichaHomologacaoRepository;
import br.com.fastshop.gan.parametros.celular.domain.ModalidadePlanoCelular;
import br.com.fastshop.gan.parametros.celular.domain.PrecoCelular;
import br.com.fastshop.gan.parametros.celular.repository.PrecoCelularRepository;
import br.com.fastshop.gan.rh.ponto.domain.Marcacao;
import br.com.fastshop.gan.rh.ponto.repository.MarcacaoRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Segunda leva de {@link EntityPersistenceRoundTripIT} — a primeira cobriu 9 das dezenas de
 * entidades do projeto; esta cobre outras 9, em 8 módulos/submódulos ainda sem nenhum round-trip
 * real (Assistência Técnica, Devolução ao Fornecedor, RH/Ponto, Diversos/Fabricante, Comissões,
 * Fiscal Saída, Homologação de Produto, Preços/Celular, Financeiro/Liberação de Crédito,
 * Cadastros/Log de Cliente) — sempre priorizando o padrão de mapeamento mais arriscado disponível
 * em cada uma: {@code @EmbeddedId} de 4 campos ({@link PrecoCelular}), chave natural não gerada
 * ({@link Fabricante}), {@code @Version} (optimistic lock, {@link FichaTecnica}), enum duplo com
 * {@code @UniqueConstraint} ({@link NotaFiscalSaida}).
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@Transactional
class EntityPersistenceRoundTripLote2IT {

    @Autowired
    private FichaTecnicaRepository fichaTecnicaRepository;

    @Autowired
    private PedidoDevolucaoCompraRepository pedidoDevolucaoCompraRepository;

    @Autowired
    private MarcacaoRepository marcacaoRepository;

    @Autowired
    private FabricanteRepository fabricanteRepository;

    @Autowired
    private ReguaValorRepository reguaValorRepository;

    @Autowired
    private NotaFiscalSaidaRepository notaFiscalSaidaRepository;

    @Autowired
    private FichaHomologacaoRepository fichaHomologacaoRepository;

    @Autowired
    private PrecoCelularRepository precoCelularRepository;

    @Autowired
    private LiberacaoCreditoRepository liberacaoCreditoRepository;

    @Autowired
    private LogAlteracaoClienteRepository logAlteracaoClienteRepository;

    @Test
    void fichaTecnicaComEnumEVersaoOtimistaRoundTrip() {
        FichaTecnica ficha = new FichaTecnica();
        ficha.setEmpresa(1);
        ficha.setFilial("14");
        ficha.setCodigoProduto("97000000000001");
        ficha.setNumeroSerie("SN-RMA-0001");
        ficha.setStatusFicha(StatusFicha.AGUARDANDO_TRIAGEM);

        FichaTecnica salva = fichaTecnicaRepository.saveAndFlush(ficha);

        FichaTecnica encontrada = fichaTecnicaRepository.findById(salva.getId()).orElseThrow();
        assertThat(encontrada.getStatusFicha()).isEqualTo(StatusFicha.AGUARDANDO_TRIAGEM);
        assertThat(encontrada.getVersao()).isNotNull();
    }

    @Test
    void pedidoDevolucaoCompraComValoresMonetariosRoundTrip() {
        PedidoDevolucaoCompra pedido = new PedidoDevolucaoCompra();
        pedido.setEmpresa(1);
        pedido.setFilial("14");
        pedido.setFornecedor("FORN0001");
        pedido.setValorIcms(new BigDecimal("120.50"));
        pedido.setDataCriacao(LocalDateTime.of(2026, 4, 1, 8, 0));

        PedidoDevolucaoCompra salvo = pedidoDevolucaoCompraRepository.saveAndFlush(pedido);

        PedidoDevolucaoCompra encontrado = pedidoDevolucaoCompraRepository.findById(salvo.getId()).orElseThrow();
        assertThat(encontrado.getValorIcms()).isEqualByComparingTo("120.50");
        assertThat(encontrado.isFechado()).isFalse();
    }

    @Test
    void marcacaoComHoraEmMinutosRoundTrip() {
        Marcacao marcacao = new Marcacao("0012345", LocalDate.of(2026, 5, 4), 480, "E");

        marcacaoRepository.saveAndFlush(marcacao);

        Marcacao encontrada = marcacaoRepository
                .findByCrachaAndDataAndHoraAndTipo("0012345", LocalDate.of(2026, 5, 4), 480, "E")
                .orElseThrow();
        assertThat(encontrada.isDescartada()).isFalse();
    }

    @Test
    void fabricanteComChaveNaturalNaoGeradaRoundTrip() {
        Fabricante fabricante = new Fabricante("SG", "Samsung");

        fabricanteRepository.saveAndFlush(fabricante);

        Fabricante encontrado = fabricanteRepository.findById("SG").orElseThrow();
        assertThat(encontrado.getNome()).isEqualTo("Samsung");
        assertThat(encontrado.isBloqueado()).isFalse();
    }

    @Test
    void reguaValorRoundTrip() {
        reguaValorRepository.saveAndFlush(new ReguaValor("_ASSCOML", "JOAO"));
        reguaValorRepository.saveAndFlush(new ReguaValor("_ASSCOML", "MARIA"));

        assertThat(reguaValorRepository.findByChaveOrderById("_ASSCOML"))
                .extracting(ReguaValor::getValor)
                .containsExactly("JOAO", "MARIA");
    }

    @Test
    void notaFiscalSaidaComDoisEnumsEUniqueConstraintRoundTrip() {
        NotaFiscalSaida nota = new NotaFiscalSaida();
        nota.setEmpresa(1);
        nota.setFilial("14");
        nota.setTipoDocumento(TipoDocumentoFiscal.VM);
        nota.setNumeroDocumento(777001L);
        nota.setSerie("01");
        nota.setDataDocumento(LocalDate.of(2026, 6, 10));

        notaFiscalSaidaRepository.saveAndFlush(nota);

        NotaFiscalSaida encontrada = notaFiscalSaidaRepository
                .findByEmpresaAndFilialAndNumeroDocumentoAndSerie(1, "14", 777001L, "01")
                .orElseThrow();
        assertThat(encontrada.getTipoDocumento()).isEqualTo(TipoDocumentoFiscal.VM);
        assertThat(encontrada.isCancelada()).isFalse();
    }

    @Test
    void fichaHomologacaoRoundTripEGateDeVendibilidade() {
        FichaHomologacao ficha = new FichaHomologacao();
        ficha.setCodigoProduto("97000000000002");
        ficha.setUsuarioAprovacaoComercial("USR1");
        ficha.setDataAprovacaoComercial(LocalDate.of(2026, 1, 5));
        ficha.setUsuarioAprovacaoFinanceira("USR2");
        ficha.setDataAprovacaoFinanceira(LocalDate.of(2026, 1, 6));
        ficha.setUsuarioAprovacaoCadastro("USR3");
        ficha.setDataAprovacaoCadastro(LocalDate.of(2026, 1, 7));

        FichaHomologacao salva = fichaHomologacaoRepository.saveAndFlush(ficha);

        FichaHomologacao encontrada = fichaHomologacaoRepository.findById(salva.getId()).orElseThrow();
        assertThat(encontrada.prontaParaEfetivacao()).isTrue();
    }

    @Test
    void precoCelularComEmbeddedIdDeQuatroCamposRoundTrip() {
        PrecoCelular preco = new PrecoCelular("07", "97000000000003", "VIVO", "POS");
        preco.setCodigoPlanoTecnico("000001");
        preco.setPreco(new BigDecimal("1999.00"));
        preco.setDataInicio(LocalDate.of(2026, 1, 1));
        preco.setDataFim(LocalDate.of(2026, 12, 31));
        preco.setRebateFinanceiro(new BigDecimal("50.00"));
        preco.setCondicaoPagamento("BO");
        preco.setModalidade(ModalidadePlanoCelular.NOVO_PLANO);
        preco.setDataCadastro(LocalDate.of(2026, 1, 1));

        precoCelularRepository.saveAndFlush(preco);

        PrecoCelular encontrado = precoCelularRepository
                .findById(new PrecoCelular.Chave("07", "97000000000003", "VIVO", "POS"))
                .orElseThrow();
        assertThat(encontrado.getPreco()).isEqualByComparingTo("1999.00");
        assertThat(encontrado.getUsuario()).isEqualTo("PRICEZ");
    }

    @Test
    void liberacaoCreditoComUniqueConstraintRoundTrip() {
        LiberacaoCredito liberacao = new LiberacaoCredito();
        liberacao.setEmpresa(1);
        liberacao.setFilial("14");
        liberacao.setNumeroDocumento("888001");
        liberacao.setSerie("01");
        liberacao.setCodigoCliente("CLI0006");
        liberacao.setTabela("01");
        liberacao.setFilialLiberacao("14");
        liberacao.setUsuarioLiberacao("Usuário de Teste");
        liberacao.setDataLiberacao(LocalDateTime.of(2026, 7, 1, 14, 30));
        liberacao.setValor(new BigDecimal("300.00"));

        liberacaoCreditoRepository.saveAndFlush(liberacao);

        LiberacaoCredito encontrada = liberacaoCreditoRepository
                .findByEmpresaAndFilialAndNumeroDocumentoAndSerie(1, "14", "888001", "01")
                .orElseThrow();
        assertThat(encontrada.getValor()).isEqualByComparingTo("300.00");
    }

    @Test
    void logAlteracaoClienteOrdenaDoMaisRecenteRoundTrip() {
        LogAlteracaoCliente antigo = new LogAlteracaoCliente();
        antigo.setPessoaCodigo("CLI0007");
        antigo.setCampo("bloqueada");
        antigo.setValorNovo("true");
        antigo.setUsuario("SISTEMA");
        antigo.setDataHora(LocalDateTime.of(2026, 1, 1, 10, 0));
        antigo.setOrigem("BLOQUEIO_API");
        logAlteracaoClienteRepository.saveAndFlush(antigo);

        LogAlteracaoCliente recente = new LogAlteracaoCliente();
        recente.setPessoaCodigo("CLI0007");
        recente.setCampo("bloqueada");
        recente.setValorAnterior("true");
        recente.setValorNovo("false");
        recente.setUsuario("SISTEMA");
        recente.setDataHora(LocalDateTime.of(2026, 2, 1, 10, 0));
        recente.setOrigem("BLOQUEIO_API");
        logAlteracaoClienteRepository.saveAndFlush(recente);

        assertThat(logAlteracaoClienteRepository.findByPessoaCodigoOrderByDataHoraDesc("CLI0007"))
                .extracting(LogAlteracaoCliente::getValorNovo)
                .containsExactly("false", "true");
    }
}
