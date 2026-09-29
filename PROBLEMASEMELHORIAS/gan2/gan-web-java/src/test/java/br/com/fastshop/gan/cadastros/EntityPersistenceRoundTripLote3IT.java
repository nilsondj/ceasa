package br.com.fastshop.gan.cadastros;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.cadastros.domain.Cidade;
import br.com.fastshop.gan.cadastros.domain.Empresa;
import br.com.fastshop.gan.cadastros.domain.EmpresaId;
import br.com.fastshop.gan.cadastros.repository.CidadeRepository;
import br.com.fastshop.gan.cadastros.repository.EmpresaRepository;
import br.com.fastshop.gan.diversos.celular.domain.OperadoraCelular;
import br.com.fastshop.gan.diversos.celular.repository.OperadoraCelularRepository;
import br.com.fastshop.gan.diversos.correio.domain.ObjetoPostal;
import br.com.fastshop.gan.diversos.correio.repository.ObjetoPostalRepository;
import br.com.fastshop.gan.fiscalentrada.domain.ControleIcmsSt;
import br.com.fastshop.gan.fiscalentrada.repository.ControleIcmsStRepository;
import br.com.fastshop.gan.listacasamento.domain.ItemListaCasamento;
import br.com.fastshop.gan.listacasamento.domain.ListaCasamento;
import br.com.fastshop.gan.listacasamento.integracao.domain.RegistroStatusAf;
import br.com.fastshop.gan.listacasamento.integracao.domain.StatusEventoAf;
import br.com.fastshop.gan.listacasamento.integracao.repository.RegistroStatusAfRepository;
import br.com.fastshop.gan.listacasamento.repository.ItemListaCasamentoRepository;
import br.com.fastshop.gan.listacasamento.repository.ListaCasamentoRepository;
import br.com.fastshop.gan.parametros.celular.domain.ModalidadePlanoCelular;
import br.com.fastshop.gan.parametros.celular.domain.PlanoCelular;
import br.com.fastshop.gan.parametros.celular.domain.TipoPlanoCelular;
import br.com.fastshop.gan.parametros.celular.repository.PlanoCelularRepository;
import br.com.fastshop.gan.parametros.precotabela.domain.TabelaPrecoItem;
import br.com.fastshop.gan.parametros.precotabela.repository.TabelaPrecoItemRepository;
import br.com.fastshop.gan.rh.domain.SaldoPontosVendedor;
import br.com.fastshop.gan.rh.ponto.domain.LiberacaoTac;
import br.com.fastshop.gan.rh.ponto.domain.TipoLiberacaoTac;
import br.com.fastshop.gan.rh.ponto.repository.LiberacaoTacRepository;
import br.com.fastshop.gan.rh.repository.SaldoPontosVendedorRepository;
import br.com.fastshop.gan.trocas.domain.OrdemColeta;
import br.com.fastshop.gan.trocas.domain.SubtipoTroca;
import br.com.fastshop.gan.trocas.domain.TipoFicha;
import br.com.fastshop.gan.trocas.domain.Troca;
import br.com.fastshop.gan.trocas.repository.OrdemColetaRepository;
import br.com.fastshop.gan.trocas.repository.TrocaRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Terceira leva de round-trip — mais 11 entidades em 11 módulos/submódulos que as duas levas
 * anteriores não tocavam (Cidade, Diversos/Celular, Diversos/Correio, Fiscal Entrada/ICMS-ST,
 * Lista de Casamento/Item, Lista de Casamento/Integração Site, Preços/Celular×2 padrões de
 * composite key diferentes, Preços/Tabela Item, Trocas/Ordem de Coleta, RH/Pontos Vendedor,
 * RH/Ponto/Liberação) — sempre priorizando o mapeamento mais arriscado disponível: chave natural
 * não gerada em duas variantes (`OperadoraCelular` string simples, `SaldoPontosVendedor` string +
 * `@Version`), `@EmbeddedId` de 2 campos (`PlanoCelular.Chave`, distinto dos 4 campos de
 * `PrecoCelular` já coberto na leva 2), FK obrigatória em cascata (`ItemListaCasamento` →
 * `ListaCasamento`, `OrdemColeta` → `Troca` → `Empresa`).
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@Transactional
class EntityPersistenceRoundTripLote3IT {

    @Autowired
    private CidadeRepository cidadeRepository;

    @Autowired
    private OperadoraCelularRepository operadoraCelularRepository;

    @Autowired
    private ObjetoPostalRepository objetoPostalRepository;

    @Autowired
    private ControleIcmsStRepository controleIcmsStRepository;

    @Autowired
    private ListaCasamentoRepository listaCasamentoRepository;

    @Autowired
    private ItemListaCasamentoRepository itemListaCasamentoRepository;

    @Autowired
    private RegistroStatusAfRepository registroStatusAfRepository;

    @Autowired
    private PlanoCelularRepository planoCelularRepository;

    @Autowired
    private TabelaPrecoItemRepository tabelaPrecoItemRepository;

    @Autowired
    private EmpresaRepository empresaRepository;

    @Autowired
    private TrocaRepository trocaRepository;

    @Autowired
    private OrdemColetaRepository ordemColetaRepository;

    @Autowired
    private SaldoPontosVendedorRepository saldoPontosVendedorRepository;

    @Autowired
    private LiberacaoTacRepository liberacaoTacRepository;

    @Test
    void cidadeComChaveNaturalLongRoundTrip() {
        Cidade cidade = new Cidade();
        cidade.setCodigo(500001L);
        cidade.setNome("Cidade de Teste");
        cidade.setUf("SP");

        cidadeRepository.saveAndFlush(cidade);

        Cidade encontrada = cidadeRepository.findById(500001L).orElseThrow();
        assertThat(encontrada.getNome()).isEqualTo("Cidade de Teste");
    }

    @Test
    void operadoraCelularComChaveNaturalStringRoundTrip() {
        operadoraCelularRepository.saveAndFlush(new OperadoraCelular("VVO", new BigDecimal("12.50")));

        OperadoraCelular encontrada = operadoraCelularRepository.findById("VVO").orElseThrow();
        assertThat(encontrada.getMargemPosPago()).isEqualByComparingTo("12.50");
        assertThat(encontrada.isAtiva()).isTrue();
    }

    @Test
    void objetoPostalRoundTripEGateDeDisponibilidade() {
        ObjetoPostal objeto = new ObjetoPostal();
        objeto.setNumeroSequencial(1001L);
        objeto.setFilialObjeto("14");
        objeto.setTipo("S");

        ObjetoPostal salvo = objetoPostalRepository.saveAndFlush(objeto);

        ObjetoPostal encontrado = objetoPostalRepository.findById(salvo.getId()).orElseThrow();
        assertThat(encontrado.disponivel()).isTrue();
    }

    @Test
    void controleIcmsStComUniqueConstraintRoundTrip() {
        ControleIcmsSt controle = new ControleIcmsSt();
        controle.setCnpjFornecedor("12345678000199");
        controle.setNumeroNotaFiscal("555001");
        controle.setDataEmissaoNota(LocalDate.of(2026, 3, 1));
        controle.setCodigoProduto("97000000000010");
        controle.setValorSt(new BigDecimal("42.10"));

        ControleIcmsSt salvo = controleIcmsStRepository.saveAndFlush(controle);

        ControleIcmsSt encontrado = controleIcmsStRepository.findById(salvo.getId()).orElseThrow();
        assertThat(encontrado.isPago()).isFalse();
        assertThat(encontrado.getValorSt()).isEqualByComparingTo("42.10");
    }

    @Test
    void itemListaCasamentoComFkObrigatoriaRoundTrip() {
        ListaCasamento lista = new ListaCasamento();
        lista.setCodigoNoivo("CLI0010");
        lista.setCodigoNoiva("CLI0011");
        lista.setDataCasamento(LocalDate.of(2026, 10, 1));
        lista.setDataEncerramento(LocalDate.of(2026, 10, 11));
        listaCasamentoRepository.saveAndFlush(lista);

        ItemListaCasamento item = new ItemListaCasamento();
        item.setLista(lista);
        item.setCodigoProduto("97000000000011");

        ItemListaCasamento salvo = itemListaCasamentoRepository.saveAndFlush(item);

        ItemListaCasamento encontrado = itemListaCasamentoRepository.findById(salvo.getId()).orElseThrow();
        assertThat(encontrado.getTabela()).isEqualTo("LC");
        assertThat(encontrado.getLista().getId()).isEqualTo(lista.getId());
    }

    @Test
    void registroStatusAfComEnumRoundTrip() {
        RegistroStatusAf registro = new RegistroStatusAf();
        registro.setItemListaId(999L);
        registro.setStatus(StatusEventoAf.CONFIRMADA);
        registro.setDataCriacao(LocalDateTime.of(2026, 4, 1, 9, 0));

        RegistroStatusAf salvo = registroStatusAfRepository.saveAndFlush(registro);

        RegistroStatusAf encontrado = registroStatusAfRepository.findById(salvo.getId()).orElseThrow();
        assertThat(encontrado.getStatus()).isEqualTo(StatusEventoAf.CONFIRMADA);
        assertThat(encontrado.isEnviado()).isFalse();
    }

    @Test
    void planoCelularComEmbeddedIdDeDoisCamposRoundTrip() {
        PlanoCelular plano = new PlanoCelular("VVO", "PS");
        plano.setTipoPlano(TipoPlanoCelular.POS_PAGO);
        plano.setModalidade(ModalidadePlanoCelular.NOVO_PLANO);
        plano.setValorPlano(new BigDecimal("89.90"));

        planoCelularRepository.saveAndFlush(plano);

        PlanoCelular encontrado = planoCelularRepository.findById(new PlanoCelular.Chave("VVO", "PS")).orElseThrow();
        assertThat(encontrado.getValorPlano()).isEqualByComparingTo("89.90");
    }

    @Test
    void tabelaPrecoItemComUniqueConstraintRoundTrip() {
        TabelaPrecoItem item = new TabelaPrecoItem();
        item.setBnum("96");
        item.setBfilial("00");
        item.setBcod("97000000000012");
        item.setPrecoEtiqueta(new BigDecimal("1500.00"));

        TabelaPrecoItem salvo = tabelaPrecoItemRepository.saveAndFlush(item);

        TabelaPrecoItem encontrado = tabelaPrecoItemRepository.findById(salvo.getId()).orElseThrow();
        assertThat(encontrado.getPrecoEtiqueta()).isEqualByComparingTo("1500.00");
        assertThat(encontrado.isServico()).isFalse();
    }

    @Test
    void ordemColetaComFkObrigatoriaEmCascataRoundTrip() {
        Empresa empresa = new Empresa();
        empresa.setId(new EmpresaId(5, "14"));
        empresa.setNome("Filial para teste de ordem de coleta");
        empresaRepository.saveAndFlush(empresa);

        Troca troca = new Troca();
        troca.setEmpresa(empresa);
        troca.setNfOrigemNumero("222001");
        troca.setNfOrigemSerie("01");
        troca.setNfOrigemFilial("14");
        troca.setTipo(TipoFicha.TROCA);
        troca.setSubtipo(SubtipoTroca.TROCA_NF_NAO_EXPEDIDA);
        troca.setDataAbertura(LocalDateTime.of(2026, 8, 1, 9, 0));
        trocaRepository.saveAndFlush(troca);

        OrdemColeta ordem = new OrdemColeta();
        ordem.setTroca(troca);
        ordem.setDataGeracao(LocalDateTime.of(2026, 8, 1, 10, 0));
        ordem.setFrotaPropria(true);

        OrdemColeta salva = ordemColetaRepository.saveAndFlush(ordem);

        OrdemColeta encontrada = ordemColetaRepository.findById(salva.getId()).orElseThrow();
        assertThat(encontrada.getTroca().getId()).isEqualTo(troca.getId());
        assertThat(encontrada.isCancelada()).isFalse();
    }

    @Test
    void saldoPontosVendedorComChaveNaturalEVersaoRoundTrip() {
        SaldoPontosVendedor saldo = new SaldoPontosVendedor("VEND0099");
        saldo.setTotalGanho(new BigDecimal("100.00"));
        saldo.setTotalUsado(new BigDecimal("30.00"));

        saldoPontosVendedorRepository.saveAndFlush(saldo);

        SaldoPontosVendedor encontrado = saldoPontosVendedorRepository.findById("VEND0099").orElseThrow();
        assertThat(encontrado.saldoDisponivel()).isEqualByComparingTo("70.00");
        assertThat(encontrado.getVersao()).isNotNull();
    }

    @Test
    void liberacaoTacComEnumRoundTrip() {
        LiberacaoTac liberacao = new LiberacaoTac();
        liberacao.setTipo(TipoLiberacaoTac.HEX);
        liberacao.setCracha("0012345");
        liberacao.setDataInicio(LocalDate.of(2026, 5, 1));
        liberacao.setHoraInicioMinutos(1080);
        liberacao.setHoraFimMinutos(1200);
        liberacao.setDataConfig(LocalDateTime.of(2026, 4, 25, 8, 0));
        liberacao.setUsuarioConfig("GER01");

        LiberacaoTac salva = liberacaoTacRepository.saveAndFlush(liberacao);

        LiberacaoTac encontrada = liberacaoTacRepository.findById(salva.getId()).orElseThrow();
        assertThat(encontrada.getTipo()).isEqualTo(TipoLiberacaoTac.HEX);
        assertThat(encontrada.cobreHorario(1100)).isTrue();
    }
}
