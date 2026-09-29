package br.com.fastshop.gan.parametros.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.cadastros.domain.Usuario;
import br.com.fastshop.gan.cadastros.repository.UsuarioRepository;
import br.com.fastshop.gan.cadastros.security.JwtService;
import br.com.fastshop.gan.diversos.celular.domain.OperadoraCelular;
import br.com.fastshop.gan.diversos.celular.repository.OperadoraCelularRepository;
import br.com.fastshop.gan.parametros.celular.domain.PlanoCelular;
import br.com.fastshop.gan.parametros.celular.repository.PlanoCelularRepository;
import br.com.fastshop.gan.parametros.domain.FaturaFreteTransportadora;
import br.com.fastshop.gan.parametros.domain.PrazoRemessaFilial;
import br.com.fastshop.gan.parametros.domain.SufixoCfop;
import br.com.fastshop.gan.parametros.domain.TabelaFrete;
import br.com.fastshop.gan.parametros.precotabela.domain.TabelaPrecoItem;
import br.com.fastshop.gan.parametros.precotabela.repository.TabelaPrecoItemRepository;
import br.com.fastshop.gan.parametros.repository.FaturaFreteTransportadoraRepository;
import br.com.fastshop.gan.parametros.repository.PrazoRemessaFilialRepository;
import br.com.fastshop.gan.parametros.repository.SufixoCfopRepository;
import br.com.fastshop.gan.parametros.repository.TabelaFreteRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes de comportamento de negócio para os 9 controllers do módulo Parâmetros que ainda não
 * tinham nenhuma cobertura de {@code MockMvc}: {@code CfopController}, {@code FeriadoController},
 * {@code FreteController}, {@code ParametroFilialController}, {@code PrazoRemessaController},
 * {@code FaturaFreteTransportadoraController}, {@code PlanoCelularController} e
 * {@code TabelaPrecoItemController}. Todos os serviços de negócio envolvidos já têm teste unitário
 * dedicado, então o foco aqui é a integração HTTP (request → serviço/banco → resposta), com um
 * caso feliz e, onde barato, um caso de erro por endpoint — não redecidir cada regra. Nenhuma das
 * entidades do módulo tem associação, então não há risco do padrão de entidade desanexada.
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@AutoConfigureMockMvc
@Transactional
class ParametrosControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private SufixoCfopRepository sufixoCfopRepository;

    @Autowired
    private TabelaFreteRepository tabelaFreteRepository;

    @Autowired
    private PrazoRemessaFilialRepository prazoRemessaFilialRepository;

    @Autowired
    private FaturaFreteTransportadoraRepository faturaFreteTransportadoraRepository;

    @Autowired
    private OperadoraCelularRepository operadoraCelularRepository;

    @Autowired
    private PlanoCelularRepository planoCelularRepository;

    @Autowired
    private TabelaPrecoItemRepository tabelaPrecoItemRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String token(String codigo) {
        Usuario usuario = new Usuario();
        usuario.setCodigo(codigo);
        usuario.setNomeReal("Usuário " + codigo);
        usuario.setSenhaHash(passwordEncoder.encode("Senha@123"));
        usuario.setGrupo("ADMIN");
        usuario.setFilial("14");
        usuario.setDesligado(false);
        usuarioRepository.saveAndFlush(usuario);
        return jwtService.gerarToken(codigo);
    }

    // ---- CfopController ----

    @Test
    void determinarVendaInternaSemSubstituicaoRetorna5102() throws Exception {
        String token = token("PAR01");

        mockMvc.perform(post("/api/parametros/fiscal/cfop/venda")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"ufFilial":"SP","ufCliente":"SP","cidadeCliente":"",
                                 "contribuinte":true,"tipoMovimento":"VM",
                                 "comSubstituicaoTributaria":false,"temConvenioIcms":false,
                                 "filialVenda":"14"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cfop").value("5102"))
                .andExpect(jsonPath("$.regra").value("INTERNA_SEM_ST"));
    }

    @Test
    void determinarVendaInternaComSubstituicaoRetorna5405() throws Exception {
        String token = token("PAR02");

        mockMvc.perform(post("/api/parametros/fiscal/cfop/venda")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"ufFilial":"SP","ufCliente":"SP","cidadeCliente":"",
                                 "contribuinte":true,"tipoMovimento":"VM",
                                 "comSubstituicaoTributaria":true,"temConvenioIcms":false,
                                 "filialVenda":"14"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cfop").value("5405"));
    }

    @Test
    void determinarMovimentoComSufixoCadastradoMontaOCfopComPrefixoDeSaidaInterna() throws Exception {
        String token = token("PAR03");
        sufixoCfopRepository.saveAndFlush(new SufixoCfop("VM", false, "102"));

        mockMvc.perform(post("/api/parametros/fiscal/cfop/movimento")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipoMovimento":"VM","movimentoDeEntrada":false,"ufOrigem":"SP",
                                 "ufDestino":"SP","comSubstituicaoTributaria":false,"fba":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cfop").value("5102"))
                .andExpect(jsonPath("$.regra").value("TABELA_VM"));
    }

    @Test
    void determinarMovimentoSemSufixoCadastradoRetorna422() throws Exception {
        String token = token("PAR04");

        mockMvc.perform(post("/api/parametros/fiscal/cfop/movimento")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipoMovimento":"XX","movimentoDeEntrada":false,"ufOrigem":"SP",
                                 "ufDestino":"SP","comSubstituicaoTributaria":false,"fba":false}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void cadastrarSufixoPersisteDeVerdade() throws Exception {
        String token = token("PAR05");

        mockMvc.perform(post("/api/parametros/fiscal/cfop/sufixos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipoMovimento":"R2","comSubstituicaoTributaria":true,"sufixo":"411"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sufixo").value("411"));

        assertThat(sufixoCfopRepository.findByTipoMovimentoAndComSubstituicaoTributaria("R2", true)).isPresent();
    }

    // ---- FeriadoController ----

    @Test
    void feriadoNacionalFixoRetornaTrueSemNenhumCadastro() throws Exception {
        String token = token("PAR06");

        mockMvc.perform(get("/api/parametros/fiscal/feriados/verificar")
                        .header("Authorization", "Bearer " + token)
                        .param("data", "2026-01-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(true));
    }

    @Test
    void feriadoNaoFixoSemCadastroRetornaFalse() throws Exception {
        String token = token("PAR07");

        mockMvc.perform(get("/api/parametros/fiscal/feriados/verificar")
                        .header("Authorization", "Bearer " + token)
                        .param("data", "2026-06-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(false));
    }

    @Test
    void diaUtilNuncaCaiEmFinalDeSemana() throws Exception {
        String token = token("PAR08");

        String resposta = mockMvc.perform(get("/api/parametros/fiscal/dia-util")
                        .header("Authorization", "Bearer " + token)
                        .param("data", "2026-06-06")
                        .param("retrocede", "false"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        LocalDate diaUtil = LocalDate.parse(resposta.replace("\"", ""));
        assertThat(diaUtil.getDayOfWeek()).isNotIn(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);
    }

    // ---- FreteController ----

    @Test
    void determinarTipoTransporteComTransportadoraFastShopRetornaFP() throws Exception {
        String token = token("PAR09");

        mockMvc.perform(post("/api/parametros/frete/tipo-transporte")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"transportadoraDoPedidoEhFastShop":true,
                                 "transportadoraDoItemPreenchida":false,
                                 "transportadoraDoItemEncontradaEmEcidentcep":false,
                                 "transportadoraRetiradaEncontradaEmScadger":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value("FP"));
    }

    @Test
    void decidirCobrancaComCondicoesTriviaisCalculaComSucesso() throws Exception {
        String token = token("PAR10");

        mockMvc.perform(post("/api/parametros/frete/decisao-cobranca")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigoFrete":"ZERO","retirada":false,
                                 "campoRetiradaPreenchido":true,"condicaoPagamentoBndes":false,
                                 "filialComEquipamentoFiscal":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.calcula").value(true));
    }

    @Test
    void calcularFretePedidoComTabelaCadastradaRetornaValorEsperado() throws Exception {
        String token = token("PAR11");
        TabelaFrete tabela = new TabelaFrete();
        tabela.setEmpresa(1);
        tabela.setFilial("14");
        tabela.setTabela("01");
        tabela.setTipoTransporte("FTC");
        tabela.setPercentualOutrasLinhas(BigDecimal.ZERO);
        tabela.setMinimoOutrasLinhas(new BigDecimal("10.00"));
        tabelaFreteRepository.saveAndFlush(tabela);

        mockMvc.perform(post("/api/parametros/frete/calcular-pedido")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"empresa":1,"filial":"14","tabela":"01","tipoTransporte":"FTC",
                                 "itens":[{"quantidade":3,"valorUnitario":999.99,
                                           "linhaBranca":false,"isento":false}]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(30.00));
    }

    @Test
    void calcularFretePedidoSemTabelaCadastradaRetorna422() throws Exception {
        String token = token("PAR12");

        mockMvc.perform(post("/api/parametros/frete/calcular-pedido")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"empresa":9,"filial":"99","tabela":"99","tipoTransporte":"FTC",
                                 "itens":[{"quantidade":1,"valorUnitario":100.00,
                                           "linhaBranca":false,"isento":false}]}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    // ---- ParametroFilialController ----

    @Test
    void criarParametroFilialPersisteDeVerdade() throws Exception {
        String token = token("PAR13");

        mockMvc.perform(post("/api/parametros/filiais")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"empresa":1,"filial":"14","pserie":"1","pserienfe":"1"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.filial").value("14"))
                .andExpect(jsonPath("$.pserie").value("1"));
    }

    // ---- PrazoRemessaController ----

    @Test
    void buscarPrazoSemFilialCadastradaRetornaPadraoDeCincoDias() throws Exception {
        String token = token("PAR14");

        mockMvc.perform(get("/api/parametros/fiscal/prazo-remessa")
                        .header("Authorization", "Bearer " + token)
                        .param("filial", "99")
                        .param("dataEntrega", "2026-06-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(5));
    }

    @Test
    void cadastrarEBuscarPrazoRetornaOValorDoDiaCorreto() throws Exception {
        String token = token("PAR15");
        mockMvc.perform(post("/api/parametros/fiscal/prazo-remessa")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"filial":"20","domingo":0,"segunda":1,"terca":1,"quarta":1,
                                 "quinta":1,"sexta":2,"sabado":0}
                                """))
                .andExpect(status().isCreated());

        // 2026-06-10 e uma quarta-feira.
        mockMvc.perform(get("/api/parametros/fiscal/prazo-remessa")
                        .header("Authorization", "Bearer " + token)
                        .param("filial", "20")
                        .param("dataEntrega", "2026-06-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(1));

        assertThat(prazoRemessaFilialRepository.findById("20")).isPresent();
    }

    // ---- FaturaFreteTransportadoraController ----

    @Test
    void validarCabecalhoComDadosValidosRetornaOk() throws Exception {
        String token = token("PAR16");

        mockMvc.perform(post("/api/parametros/frete/transportadora/validar-cabecalho")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"dataVencimento":"%s","dataVencimentoJaPreenchida":false,
                                 "quantidadeConhecimentos":5,"valorFatura":1000.00}
                                """.formatted(LocalDate.now().plusDays(5))))
                .andExpect(status().isOk());
    }

    @Test
    void validarCabecalhoComValorFaturaZeroRetorna422() throws Exception {
        String token = token("PAR17");

        mockMvc.perform(post("/api/parametros/frete/transportadora/validar-cabecalho")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"dataVencimento":"%s","dataVencimentoJaPreenchida":false,
                                 "quantidadeConhecimentos":5,"valorFatura":0}
                                """.formatted(LocalDate.now().plusDays(5))))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void reconciliarTotaisRetornaOMaiorValorEntreGravadoERecalculado() throws Exception {
        String token = token("PAR18");

        mockMvc.perform(post("/api/parametros/frete/transportadora/reconciliar-totais")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantidadeGravada":3,"quantidadeRecalculada":5,
                                 "valorGravado":100.00,"valorRecalculado":80.00}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantidadeConhecimentos").value(5))
                .andExpect(jsonPath("$.valorFatura").value(100.00));
    }

    @Test
    void ratearDistribuiProporcionalmenteEUltimaNotaAbsorveOResiduo() throws Exception {
        String token = token("PAR19");

        mockMvc.perform(post("/api/parametros/frete/transportadora/rateio")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"valorTotalFatura":100.00,"tituloJaGerado":false,
                                 "itens":[{"chaveNotaFiscal":"NF1","cubagem":1},
                                           {"chaveNotaFiscal":"NF2","cubagem":2}]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].valorRateado").value(33.33))
                .andExpect(jsonPath("$[1].valorRateado").value(66.67));
    }

    @Test
    void ratearComTituloJaGeradoRetorna422() throws Exception {
        String token = token("PAR20");

        mockMvc.perform(post("/api/parametros/frete/transportadora/rateio")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"valorTotalFatura":100.00,"tituloJaGerado":true,
                                 "itens":[{"chaveNotaFiscal":"NF1","cubagem":1}]}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void efetivarPrimeiraVezRetornaTrueSegundaVezRetornaFalse() throws Exception {
        String token = token("PAR21");
        FaturaFreteTransportadora fatura = new FaturaFreteTransportadora();
        fatura.setEmpresa(1);
        fatura.setFilial("14");
        fatura.setCodigoTransportadora("TR01");
        fatura.setNumeroFatura(700001L);
        fatura.setSerie("01");
        fatura.setDataEmissao(LocalDate.of(2026, 6, 1));
        fatura.setTituloGerado(false);
        long id = faturaFreteTransportadoraRepository.saveAndFlush(fatura).getId();

        mockMvc.perform(post("/api/parametros/frete/transportadora/" + id + "/efetivar")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(true));

        mockMvc.perform(post("/api/parametros/frete/transportadora/" + id + "/efetivar")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(false));

        FaturaFreteTransportadora relida = faturaFreteTransportadoraRepository.findById(id).orElseThrow();
        assertThat(relida.isTituloGerado()).isTrue();
    }

    @Test
    void efetivarSemDataDeEmissaoRetorna422() throws Exception {
        String token = token("PAR22");
        FaturaFreteTransportadora fatura = new FaturaFreteTransportadora();
        fatura.setEmpresa(1);
        fatura.setFilial("14");
        fatura.setCodigoTransportadora("TR02");
        fatura.setNumeroFatura(700002L);
        fatura.setSerie("01");
        fatura.setTituloGerado(false);
        long id = faturaFreteTransportadoraRepository.saveAndFlush(fatura).getId();

        mockMvc.perform(post("/api/parametros/frete/transportadora/" + id + "/efetivar")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity());
    }

    // ---- PlanoCelularController ----

    @Test
    void importarPlanoComOperadoraCadastradaPersisteDeVerdade() throws Exception {
        String token = token("PAR23");
        operadoraCelularRepository.saveAndFlush(new OperadoraCelular("VIVO", BigDecimal.ZERO));

        mockMvc.perform(post("/api/parametros/celular/planos/importar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"linhas":[{"operadora":"VIVO","codigoPlano":"PLANO01",
                                            "planoAtivo":"S","tipoPlano":"R","tecel":"N",
                                            "modalidade":"1","valorPlano":49.90}]}
                                """))
                .andExpect(status().isNoContent());

        PlanoCelular relido = planoCelularRepository.findById(new PlanoCelular.Chave("VIVO", "PLANO01"))
                .orElseThrow();
        assertThat(relido.isAtivo()).isTrue();
        assertThat(relido.getValorPlano()).isEqualByComparingTo("49.90");
    }

    @Test
    void importarPlanoComOperadoraNaoCadastradaRetorna422() throws Exception {
        String token = token("PAR24");

        mockMvc.perform(post("/api/parametros/celular/planos/importar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"linhas":[{"operadora":"INEXISTENTE","codigoPlano":"PLANO02",
                                            "planoAtivo":"S","tipoPlano":"R","tecel":"N",
                                            "modalidade":"1","valorPlano":49.90}]}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void esgotarRebateSemNenhumPrecoCadastradoRetorna204SemFalhar() throws Exception {
        String token = token("PAR25");

        mockMvc.perform(post("/api/parametros/celular/rebates/REBATE_INEXISTENTE/esgotar")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
    }

    // ---- TabelaPrecoItemController ----

    private long criarItemTabelaPreco(String bnum, String bfilial, String bcod) {
        TabelaPrecoItem item = new TabelaPrecoItem();
        item.setBnum(bnum);
        item.setBfilial(bfilial);
        item.setBcod(bcod);
        item.setServico(false);
        item.setPrecoEtiqueta(new BigDecimal("100.00"));
        return tabelaPrecoItemRepository.saveAndFlush(item).getId();
    }

    @Test
    void recalcularComSucessoPersisteDeVerdade() throws Exception {
        String token = token("PAR26");
        long id = criarItemTabelaPreco("01", "14", "PROD001");

        mockMvc.perform(post("/api/parametros/tabela-preco/" + id + "/recalcular")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"custoReposicao":100.00,"comissaoVendedor":2,"aliquotaIcms":18,
                                 "percentualPis":1.65,"percentualCofins":7.60,"percentualBljp":0,
                                 "percentualBlja":0,"percentualBadm":0,"percentualGanho":10,
                                 "percentualAdicional":0,"taxaJurosPeriodo":0,"taxaPromocional":0,
                                 "nProc":0,"tabelaDeLoja":false,"lote":false,
                                 "aprovadorLogado":"PAR26"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comissaoVendedor").value(2));

        TabelaPrecoItem relido = tabelaPrecoItemRepository.findById(id).orElseThrow();
        assertThat(relido.getAliquotaIcms()).isEqualByComparingTo("18");
    }

    @Test
    void recalcularItemInexistenteRetorna422() throws Exception {
        String token = token("PAR27");

        mockMvc.perform(post("/api/parametros/tabela-preco/999999/recalcular")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"custoReposicao":100.00,"nProc":0,"tabelaDeLoja":false,"lote":false}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void listarPorTabelaRetornaOsItensCadastrados() throws Exception {
        String token = token("PAR28");
        criarItemTabelaPreco("02", "15", "PROD002");
        criarItemTabelaPreco("02", "15", "PROD003");
        criarItemTabelaPreco("03", "15", "PROD004");

        mockMvc.perform(get("/api/parametros/tabela-preco/02/15")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }
}
