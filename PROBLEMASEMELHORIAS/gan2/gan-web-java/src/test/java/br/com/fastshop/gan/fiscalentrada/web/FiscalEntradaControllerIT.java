package br.com.fastshop.gan.fiscalentrada.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.cadastros.domain.Usuario;
import br.com.fastshop.gan.cadastros.repository.UsuarioRepository;
import br.com.fastshop.gan.cadastros.security.JwtService;
import br.com.fastshop.gan.fiscalentrada.domain.ControleIcmsSt;
import br.com.fastshop.gan.fiscalentrada.domain.RegraPiscoent;
import br.com.fastshop.gan.fiscalentrada.repository.ControleIcmsStRepository;
import br.com.fastshop.gan.fiscalentrada.repository.RegraPiscoentRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes de comportamento de negócio para {@code SaldoTerceiroController},
 * {@code ControleIcmsStController}, {@code PisCofinsEntradaController} e
 * {@code ImportacaoRpsController} — nenhuma das entidades envolvidas
 * ({@code SaldoTerceiro}/{@code ResultadoPisCofins}/{@code ResultadoImportacaoRps}/
 * {@code ResultadoContabilizacaoNfse} são records calculados em memória;
 * {@code ControleIcmsSt}/{@code RegraPiscoent} não têm nenhuma associação, só colunas escalares)
 * pode disparar o padrão de bug de entidade desanexada, então este teste foca em regra de negócio,
 * sem {@code TestTransaction}. {@code ImportacaoRpsService}/{@code NfseContabilizacaoService} já
 * têm teste unitário dedicado; aqui o foco é a integração HTTP (request → serviço → resposta).
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@AutoConfigureMockMvc
@Transactional
class FiscalEntradaControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private ControleIcmsStRepository controleIcmsStRepository;

    @Autowired
    private RegraPiscoentRepository regraPiscoentRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String token(String codigo) {
        Usuario usuario = new Usuario();
        usuario.setCodigo(codigo);
        usuario.setNomeReal("Usuário " + codigo);
        usuario.setSenhaHash(passwordEncoder.encode("Senha@123"));
        usuario.setGrupo("GERENTE");
        usuario.setFilial("14");
        usuario.setDesligado(false);
        usuarioRepository.saveAndFlush(usuario);
        return jwtService.gerarToken(codigo);
    }

    // ---- SaldoTerceiroController ----

    @Test
    void recalcularSomaEntradasESubtraiSaidas() throws Exception {
        String token = token("FE01");

        mockMvc.perform(post("/api/fiscal-entrada/terceiros/recalcular")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                [{"quantidade":10,"valor":100.00,"ves":"ENTRADA"},
                                 {"quantidade":3,"valor":30.00,"ves":"SAIDA"}]
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantidade").value(7))
                .andExpect(jsonPath("$.valor").value(70.00));
    }

    @Test
    void recalcularComListaVaziaRetorna400() throws Exception {
        String token = token("FE02");

        mockMvc.perform(post("/api/fiscal-entrada/terceiros/recalcular")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[]"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void inverterVesDeDocumentoEntradaParaFastShopRetornaSaida() throws Exception {
        String token = token("FE03");

        mockMvc.perform(get("/api/fiscal-entrada/terceiros/inverter-ves")
                        .header("Authorization", "Bearer " + token)
                        .param("documentoEhEntradaParaFastShop", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value("SAIDA"));
    }

    @Test
    void inverterVesDeDocumentoQueNaoEhEntradaParaFastShopRetornaEntrada() throws Exception {
        String token = token("FE04");

        mockMvc.perform(get("/api/fiscal-entrada/terceiros/inverter-ves")
                        .header("Authorization", "Bearer " + token)
                        .param("documentoEhEntradaParaFastShop", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value("ENTRADA"));
    }

    // ---- ControleIcmsStController ----

    @Test
    void confirmarRecolhimentoDeRegistroNovoCriaEPersisteDeVerdade() throws Exception {
        String token = token("FE05");

        String resposta = mockMvc.perform(post("/api/fiscal-entrada/icms-st/confirmar-recolhimento")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cnpjFornecedor":"11222333000181","numeroNotaFiscal":"800001",
                                 "dataEmissaoNota":"2026-06-01","codigoProduto":"PROD001",
                                 "valorSt":150.00,"dataPagamento":"2026-06-10"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pago").value(true))
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(resposta).get("id").asLong();

        ControleIcmsSt relido = controleIcmsStRepository.findById(id).orElseThrow();
        assertThat(relido.getValorSt()).isEqualByComparingTo("150.00");
        assertThat(relido.isPago()).isTrue();
        assertThat(relido.getObservacaoPagamento()).startsWith("FE05");
    }

    @Test
    void confirmarRecolhimentoDeRegistroJaContabilizadoRetorna422() throws Exception {
        String token = token("FE06");
        ControleIcmsSt existente = new ControleIcmsSt();
        existente.setCnpjFornecedor("11222333000182");
        existente.setNumeroNotaFiscal("800002");
        existente.setDataEmissaoNota(java.time.LocalDate.of(2026, 6, 1));
        existente.setCodigoProduto("PROD002");
        existente.setPago(true);
        existente.setContabilizado(true);
        controleIcmsStRepository.saveAndFlush(existente);

        mockMvc.perform(post("/api/fiscal-entrada/icms-st/confirmar-recolhimento")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cnpjFornecedor":"11222333000182","numeroNotaFiscal":"800002",
                                 "dataEmissaoNota":"2026-06-01","codigoProduto":"PROD002",
                                 "valorSt":50.00}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void gerarGareParaItemNaoPagoRetorna422() throws Exception {
        String token = token("FE07");
        ControleIcmsSt naoPago = new ControleIcmsSt();
        naoPago.setCnpjFornecedor("11222333000183");
        naoPago.setNumeroNotaFiscal("800003");
        naoPago.setDataEmissaoNota(java.time.LocalDate.of(2026, 6, 1));
        naoPago.setCodigoProduto("PROD003");
        naoPago.setPago(false);
        long id = controleIcmsStRepository.saveAndFlush(naoPago).getId();

        mockMvc.perform(post("/api/fiscal-entrada/icms-st/" + id + "/gerar-gare")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void gerarGareEDepoisContabilizarPersistemDeVerdade() throws Exception {
        String token = token("FE08");
        ControleIcmsSt pago = new ControleIcmsSt();
        pago.setCnpjFornecedor("11222333000184");
        pago.setNumeroNotaFiscal("800004");
        pago.setDataEmissaoNota(java.time.LocalDate.of(2026, 6, 1));
        pago.setCodigoProduto("PROD004");
        pago.setPago(true);
        long id = controleIcmsStRepository.saveAndFlush(pago).getId();

        mockMvc.perform(post("/api/fiscal-entrada/icms-st/" + id + "/gerar-gare")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gareGerada").value(true));

        mockMvc.perform(post("/api/fiscal-entrada/icms-st/" + id + "/contabilizar")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contabilizado").value(true));

        ControleIcmsSt relido = controleIcmsStRepository.findById(id).orElseThrow();
        assertThat(relido.isGareGerada()).isTrue();
        assertThat(relido.isContabilizado()).isTrue();
    }

    @Test
    void contabilizarDuasVezesNaSegundaRetorna422() throws Exception {
        String token = token("FE09");
        ControleIcmsSt jaContabilizado = new ControleIcmsSt();
        jaContabilizado.setCnpjFornecedor("11222333000185");
        jaContabilizado.setNumeroNotaFiscal("800005");
        jaContabilizado.setDataEmissaoNota(java.time.LocalDate.of(2026, 6, 1));
        jaContabilizado.setCodigoProduto("PROD005");
        jaContabilizado.setPago(true);
        jaContabilizado.setContabilizado(true);
        long id = controleIcmsStRepository.saveAndFlush(jaContabilizado).getId();

        mockMvc.perform(post("/api/fiscal-entrada/icms-st/" + id + "/contabilizar")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void buscarControleInexistenteRetorna422() throws Exception {
        String token = token("FE10");

        mockMvc.perform(get("/api/fiscal-entrada/icms-st/999999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void importarComoPagoParaRegistroInexistenteRetorna422() throws Exception {
        String token = token("FE11");

        mockMvc.perform(post("/api/fiscal-entrada/icms-st/importar-pago")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cnpjFornecedor":"99999999000199","numeroNotaFiscal":"999999",
                                 "dataEmissaoNota":"2026-06-01","codigoProduto":"INEXISTENTE"}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    // ---- PisCofinsEntradaController ----

    @Test
    void determinarComMateriaPrimaOuBemComReducaoBaseNegativaIgnoraTabelaERetornaSemCredito()
            throws Exception {
        String token = token("FE12");

        mockMvc.perform(post("/api/fiscal-entrada/pis-cofins/determinar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cfop":"5101","linhaProduto":"L1","codigoProduto":"P1",
                                 "tipoMovimento":"M1","suframa":false,
                                 "materiaPrimaOuBemComReducaoBaseNegativa":true,
                                 "notaOrigemBonificacao":false,"devolucaoEmFilialBlocoK":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cstPis").value("98"))
                .andExpect(jsonPath("$.cstCofins").value("98"))
                .andExpect(jsonPath("$.regra").value("SEM_CREDITO_MP_BEM_OU_BONIFICACAO"));
    }

    @Test
    void determinarComNotaOrigemBonificacaoRetornaSemCredito() throws Exception {
        String token = token("FE13");

        mockMvc.perform(post("/api/fiscal-entrada/pis-cofins/determinar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cfop":"5101","linhaProduto":"L1","codigoProduto":"P1",
                                 "tipoMovimento":"M1","suframa":false,
                                 "materiaPrimaOuBemComReducaoBaseNegativa":false,
                                 "notaOrigemBonificacao":true,"devolucaoEmFilialBlocoK":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.regra").value("SEM_CREDITO_MP_BEM_OU_BONIFICACAO"));
    }

    @Test
    void determinarSemNenhumaRegraCadastradaRetornaPadrao() throws Exception {
        String token = token("FE14");

        mockMvc.perform(post("/api/fiscal-entrada/pis-cofins/determinar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cfop":"5199","linhaProduto":"LX","codigoProduto":"PX",
                                 "tipoMovimento":"MX","suframa":false,
                                 "materiaPrimaOuBemComReducaoBaseNegativa":false,
                                 "notaOrigemBonificacao":false,"devolucaoEmFilialBlocoK":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cstPis").value("70"))
                .andExpect(jsonPath("$.cstCofins").value("70"))
                .andExpect(jsonPath("$.regra").value("PADRAO"));
    }

    private void criarRegraPiscoent(String cfop, String linha, String produto, String tipoMovimento,
                                     boolean suframa, String cstPis, String aliquotaPis, String cstCofins,
                                     String aliquotaCofins) {
        RegraPiscoent regra = new RegraPiscoent();
        regra.setCfop(cfop);
        regra.setLinha(linha);
        regra.setProduto(produto);
        regra.setTipoMovimento(tipoMovimento);
        regra.setSuframa(suframa);
        regra.setCstPis(cstPis);
        regra.setAliquotaPis(new java.math.BigDecimal(aliquotaPis));
        regra.setCstCofins(cstCofins);
        regra.setAliquotaCofins(new java.math.BigDecimal(aliquotaCofins));
        regraPiscoentRepository.saveAndFlush(regra);
    }

    @Test
    void determinarComRegraExataNaTabelaRetornaValoresDaRegra() throws Exception {
        String token = token("FE15");
        criarRegraPiscoent("5102", "L1", "P1", "M1", false, "01", "1.6500", "02", "7.6000");

        mockMvc.perform(post("/api/fiscal-entrada/pis-cofins/determinar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cfop":"5102","linhaProduto":"L1","codigoProduto":"P1",
                                 "tipoMovimento":"M1","suframa":false,
                                 "materiaPrimaOuBemComReducaoBaseNegativa":false,
                                 "notaOrigemBonificacao":false,"devolucaoEmFilialBlocoK":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cstPis").value("01"))
                .andExpect(jsonPath("$.cstCofins").value("02"))
                .andExpect(jsonPath("$.regra").value("TABELA"));
    }

    @Test
    void determinarSemMatchEspecificoCaiNoCuringaTotalDaCascata() throws Exception {
        String token = token("FE16");
        criarRegraPiscoent("5103", "TT", "TT", "TT", false, "99", "0.0000", "99", "0.0000");

        mockMvc.perform(post("/api/fiscal-entrada/pis-cofins/determinar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cfop":"5103","linhaProduto":"L9","codigoProduto":"P9",
                                 "tipoMovimento":"M9","suframa":false,
                                 "materiaPrimaOuBemComReducaoBaseNegativa":false,
                                 "notaOrigemBonificacao":false,"devolucaoEmFilialBlocoK":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cstPis").value("99"))
                .andExpect(jsonPath("$.cstCofins").value("99"))
                .andExpect(jsonPath("$.regra").value("TABELA"));
    }

    @Test
    void determinarComDevolucaoEmFilialBlocoKReclassificaCstsDaTabela() throws Exception {
        String token = token("FE17");
        criarRegraPiscoent("5104", "L1", "P1", "M1", false, "01", "1.6500", "04", "3.0000");

        mockMvc.perform(post("/api/fiscal-entrada/pis-cofins/determinar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cfop":"5104","linhaProduto":"L1","codigoProduto":"P1",
                                 "tipoMovimento":"M1","suframa":false,
                                 "materiaPrimaOuBemComReducaoBaseNegativa":false,
                                 "notaOrigemBonificacao":false,"devolucaoEmFilialBlocoK":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cstPis").value("50"))
                .andExpect(jsonPath("$.cstCofins").value("70"))
                .andExpect(jsonPath("$.regra").value("TABELA_BLOCO_K"));
    }

    @Test
    void cadastrarRegraComSucessoPersisteDeVerdade() throws Exception {
        String token = token("FE18");

        String resposta = mockMvc.perform(post("/api/fiscal-entrada/pis-cofins/regras")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cfop":"5105","linha":"L2","produto":"P2","tipoMovimento":"M2",
                                 "suframa":true,"cstPis":"06","aliquotaPis":0,
                                 "cstCofins":"06","aliquotaCofins":0}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cfop").value("5105"))
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(resposta).get("id").asLong();

        RegraPiscoent relida = regraPiscoentRepository.findById(id).orElseThrow();
        assertThat(relida.getProduto()).isEqualTo("P2");
        assertThat(relida.isSuframa()).isTrue();
        assertThat(relida.getCstPis()).isEqualTo("06");
    }

    // ---- ImportacaoRpsController ----

    @Test
    void processarLinhaComInscricaoMunicipalNaoEncontradaRetorna422() throws Exception {
        String token = token("FE19");

        mockMvc.perform(post("/api/fiscal-entrada/rps/processar-linha")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"inscricaoMunicipalPrestadorEncontrada":false,"rpsEncontrado":true,
                                 "situacaoNota":"VALIDA","numeroNfse":100,"dataNfse":"2026-06-01",
                                 "notaJaCanceladaAntes":false}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void processarLinhaComRpsNaoEncontradoRetorna422() throws Exception {
        String token = token("FE20");

        mockMvc.perform(post("/api/fiscal-entrada/rps/processar-linha")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"inscricaoMunicipalPrestadorEncontrada":true,"rpsEncontrado":false,
                                 "situacaoNota":"VALIDA","numeroNfse":100,"dataNfse":"2026-06-01",
                                 "notaJaCanceladaAntes":false}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void processarLinhaComNotaCanceladaPelaPrimeiraVezDisparaCancelamento() throws Exception {
        String token = token("FE21");

        mockMvc.perform(post("/api/fiscal-entrada/rps/processar-linha")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"inscricaoMunicipalPrestadorEncontrada":true,"rpsEncontrado":true,
                                 "situacaoNota":"CANCELADA","numeroNfse":200,"notaJaCanceladaAntes":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dispararCancelamento").value(true))
                .andExpect(jsonPath("$.numeroNfseCancelamento").value(200));
    }

    @Test
    void processarLinhaComNotaJaCanceladaAntesNaoDisparaCancelamentoDeNovo() throws Exception {
        String token = token("FE22");

        mockMvc.perform(post("/api/fiscal-entrada/rps/processar-linha")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"inscricaoMunicipalPrestadorEncontrada":true,"rpsEncontrado":true,
                                 "situacaoNota":"CANCELADA","numeroNfse":200,"notaJaCanceladaAntes":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dispararCancelamento").value(false));
    }

    @Test
    void processarLinhaComNotaValidaRetornaNumeroEDataDaNfse() throws Exception {
        String token = token("FE23");

        mockMvc.perform(post("/api/fiscal-entrada/rps/processar-linha")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"inscricaoMunicipalPrestadorEncontrada":true,"rpsEncontrado":true,
                                 "situacaoNota":"VALIDA","numeroNfse":300,"dataNfse":"2026-06-15",
                                 "notaJaCanceladaAntes":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dispararCancelamento").value(false))
                .andExpect(jsonPath("$.numeroNfse").value(300))
                .andExpect(jsonPath("$.dataEmissaoNfse").value("2026-06-15"));
    }

    @Test
    void contabilizarComNotaNaoContabilizadaENfseIndicaDeveContabilizar() throws Exception {
        String token = token("FE24");

        mockMvc.perform(post("/api/fiscal-entrada/rps/contabilizar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"flagContabilizado":false,"numeroNfse":400,"numeroNfseCancelamento":0,
                                 "statusAtual":"1","cartaoPosa":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deveContabilizar").value(true))
                .andExpect(jsonPath("$.deveContabilizarAvp").value(false));
    }

    @Test
    void contabilizarComStatusDeTransicaoIndicaAguardandoEnvioCancelamento() throws Exception {
        String token = token("FE25");

        mockMvc.perform(post("/api/fiscal-entrada/rps/contabilizar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"flagContabilizado":false,"numeroNfse":500,"numeroNfseCancelamento":0,
                                 "statusAtual":"4","cartaoPosa":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deveContabilizarAvp").value(true))
                .andExpect(jsonPath("$.novoStatus").value("6"));
    }
}
