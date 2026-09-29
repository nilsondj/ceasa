package br.com.fastshop.gan.assistenciatecnica.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.fastshop.gan.assistenciatecnica.domain.FichaTecnica;
import br.com.fastshop.gan.assistenciatecnica.domain.StatusFicha;
import br.com.fastshop.gan.assistenciatecnica.repository.FichaTecnicaRepository;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain.PedidoDevolucaoCompra;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.repository.PedidoDevolucaoCompraRepository;
import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.cadastros.domain.Usuario;
import br.com.fastshop.gan.cadastros.repository.UsuarioRepository;
import br.com.fastshop.gan.cadastros.security.JwtService;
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
 * Testes de comportamento de negócio para {@code FichaTecnicaController} e
 * {@code PedidoDevolucaoCompraController} — fecham o módulo Assistência Técnica. Cada serviço
 * envolvido ({@code CriacaoFichaService}, {@code TriagemService}, {@code OrcamentoAtService},
 * {@code ArquivamentoFichaService}, {@code GeraLogAtService},
 * {@code CriacaoPedidoDevolucaoCompraService}, {@code FechamentoPedidoDevolucaoCompraService}) já
 * tem teste unitário dedicado, então este foca no ciclo de vida via HTTP e na integração real
 * entre os dois controllers (fechar um pedido de devolução arquiva de verdade a ficha técnica
 * vinculada). Nenhuma entidade do módulo tem associação lazy arriscada: {@code FichaTecnica} não
 * tem nenhuma associação, e {@code LogFicha#ficha} é {@code @ManyToOne} padrão (EAGER), então não
 * há risco do padrão de entidade desanexada.
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@AutoConfigureMockMvc
@Transactional
class AssistenciaTecnicaControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private FichaTecnicaRepository fichaTecnicaRepository;

    @Autowired
    private PedidoDevolucaoCompraRepository pedidoRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String token(String codigo) {
        Usuario usuario = new Usuario();
        usuario.setCodigo(codigo);
        usuario.setNomeReal("Usuário " + codigo);
        usuario.setSenhaHash(passwordEncoder.encode("Senha@123"));
        usuario.setGrupo("SAC");
        usuario.setFilial("14");
        usuario.setDesligado(false);
        usuarioRepository.saveAndFlush(usuario);
        return jwtService.gerarToken(codigo);
    }

    private long criarFichaViaHttp(String token, String numeroSerie) throws Exception {
        String resposta = mockMvc.perform(post("/api/assistencia-tecnica/fichas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"empresa":1,"filial":"14","codigoProduto":"PROD001",
                                 "numeroSerie":"%s","flag":"E","motivo":"A"}
                                """.formatted(numeroSerie)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(resposta).get("id").asLong();
    }

    // ---- FichaTecnicaController ----

    @Test
    void criarComSucessoPersisteDeVerdadeEIniciaAguardandoTriagem() throws Exception {
        String token = token("AT01");

        long id = criarFichaViaHttp(token, "SN00123ABC");

        FichaTecnica relida = fichaTecnicaRepository.findById(id).orElseThrow();
        assertThat(relida.getStatusFicha()).isEqualTo(StatusFicha.AGUARDANDO_TRIAGEM);
        assertThat(relida.isTriada()).isFalse();
    }

    @Test
    void criarComNumeroSerieFakeRetorna422() throws Exception {
        String token = token("AT02");

        mockMvc.perform(post("/api/assistencia-tecnica/fichas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"empresa":1,"filial":"14","codigoProduto":"PROD001",
                                 "numeroSerie":"111111","flag":"E","motivo":"A"}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void criarComFichaJaExistenteAtivaRetorna422() throws Exception {
        String token = token("AT03");
        criarFichaViaHttp(token, "SN00456DEF");

        mockMvc.perform(post("/api/assistencia-tecnica/fichas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"empresa":1,"filial":"14","codigoProduto":"PROD001",
                                 "numeroSerie":"SN00456DEF","flag":"E","motivo":"A"}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void buscarFichaInexistenteRetorna422() throws Exception {
        String token = token("AT04");

        mockMvc.perform(get("/api/assistencia-tecnica/fichas/999999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void triagemComSucessoAtualizaStatusEPersisteDeVerdade() throws Exception {
        String token = token("AT05");
        long id = criarFichaViaHttp(token, "SN00789GHI");

        mockMvc.perform(post("/api/assistencia-tecnica/fichas/" + id + "/triagem")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classificacao":2,"dentroRegra":true,"motivo":"Avaria leve",
                                 "usuarioComPermissaoAlterarTriagem":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusFicha").value("TRIAGEM_CONCLUIDA"))
                .andExpect(jsonPath("$.triada").value(true));

        FichaTecnica relida = fichaTecnicaRepository.findById(id).orElseThrow();
        assertThat(relida.getClassificacaoTriagem()).isEqualTo(2);
    }

    @Test
    void triagemComMotivoEmBrancoRetorna400() throws Exception {
        String token = token("AT06");
        long id = criarFichaViaHttp(token, "SN00321JKL");

        mockMvc.perform(post("/api/assistencia-tecnica/fichas/" + id + "/triagem")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classificacao":2,"dentroRegra":true,"motivo":"",
                                 "usuarioComPermissaoAlterarTriagem":false}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void triagemDeFichaJaTriadaSemPermissaoRetorna422() throws Exception {
        String token = token("AT07");
        long id = criarFichaViaHttp(token, "SN00654MNO");
        mockMvc.perform(post("/api/assistencia-tecnica/fichas/" + id + "/triagem")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classificacao":2,"dentroRegra":true,"motivo":"Primeira triagem",
                                 "usuarioComPermissaoAlterarTriagem":false}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/assistencia-tecnica/fichas/" + id + "/triagem")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classificacao":3,"dentroRegra":true,"motivo":"Segunda tentativa",
                                 "usuarioComPermissaoAlterarTriagem":false}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void lancarOrcamentoEAprovarAtualizaStatusEPersisteDeVerdade() throws Exception {
        String token = token("AT08");
        long id = criarFichaViaHttp(token, "SN00987PQR");

        mockMvc.perform(post("/api/assistencia-tecnica/fichas/" + id + "/orcamento")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"observacao":"Orcamento de R$500,00"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusFicha").value("EM_APROVACAO_ORCAMENTO"));

        mockMvc.perform(post("/api/assistencia-tecnica/fichas/" + id + "/orcamento/aprovar")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusFicha").value("TRIAGEM_CONCLUIDA"));

        FichaTecnica relida = fichaTecnicaRepository.findById(id).orElseThrow();
        assertThat(relida.getStatusFicha()).isEqualTo(StatusFicha.TRIAGEM_CONCLUIDA);
    }

    @Test
    void arquivarComSucessoEDepoisRecuperarRestauraOEstadoAnterior() throws Exception {
        String token = token("AT09");
        long id = criarFichaViaHttp(token, "SN00159STU");

        mockMvc.perform(post("/api/assistencia-tecnica/fichas/" + id + "/arquivar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"evento":"AJUSTE_MANUAL_REVERSA","status":"ENCERRADA",
                                 "observacao":"Arquivamento manual de teste"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.arquivada").value(true));

        mockMvc.perform(post("/api/assistencia-tecnica/fichas/" + id + "/recuperar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"observacao":"Recuperacao de teste"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.arquivada").value(false))
                .andExpect(jsonPath("$.statusFicha").value("AGUARDANDO_TRIAGEM"));

        FichaTecnica relida = fichaTecnicaRepository.findById(id).orElseThrow();
        assertThat(relida.isArquivada()).isFalse();
    }

    @Test
    void arquivarFichaJaArquivadaRetorna422() throws Exception {
        String token = token("AT10");
        long id = criarFichaViaHttp(token, "SN00753VWX");
        mockMvc.perform(post("/api/assistencia-tecnica/fichas/" + id + "/arquivar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"evento":"AJUSTE_MANUAL_REVERSA","status":"ENCERRADA"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/assistencia-tecnica/fichas/" + id + "/arquivar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"evento":"AJUSTE_MANUAL_REVERSA","status":"ENCERRADA"}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void logRetornaHistoricoEmOrdemDecrescente() throws Exception {
        String token = token("AT11");
        long id = criarFichaViaHttp(token, "SN00852YZA");
        mockMvc.perform(post("/api/assistencia-tecnica/fichas/" + id + "/triagem")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classificacao":1,"dentroRegra":true,"motivo":"Motivo",
                                 "usuarioComPermissaoAlterarTriagem":false}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/assistencia-tecnica/fichas/" + id + "/log")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].sequencia").value(2))
                .andExpect(jsonPath("$[1].sequencia").value(1));
    }

    // ---- PedidoDevolucaoCompraController ----

    private long criarPedidoViaHttp(String token) throws Exception {
        String resposta = mockMvc.perform(post("/api/assistencia-tecnica/devolucao-fornecedor/pedidos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"empresa":1,"filial":"14","fornecedor":"FORN001",
                                 "chaveDocumentoEstoque":"CHV001","valorIcms":100.00,
                                 "valorIcmsSt":0,"valorIpi":10.00,"valorPis":2.00,
                                 "valorCofins":8.00,"valorFrete":5.00,"valorEncargoCompra":1.00,
                                 "itens":[{"codigoProduto":"PROD001","quantidade":3,
                                           "custoReposicaoSimples":50.00}]}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(resposta).get("id").asLong();
    }

    @Test
    void criarPedidoComItensPersisteDeVerdade() throws Exception {
        String token = token("AT12");

        long id = criarPedidoViaHttp(token);

        PedidoDevolucaoCompra relido = pedidoRepository.findById(id).orElseThrow();
        assertThat(relido.getFornecedor()).isEqualTo("FORN001");
        assertThat(relido.isFechado()).isFalse();
    }

    @Test
    void criarPedidoSemItensRetorna400() throws Exception {
        String token = token("AT13");

        mockMvc.perform(post("/api/assistencia-tecnica/devolucao-fornecedor/pedidos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"empresa":1,"filial":"14","fornecedor":"FORN002","itens":[]}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void vincularFichaAoPedidoPersisteDeVerdade() throws Exception {
        String token = token("AT14");
        long pedidoId = criarPedidoViaHttp(token);
        long fichaId = criarFichaViaHttp(token, "SN00951BCD");

        mockMvc.perform(post("/api/assistencia-tecnica/devolucao-fornecedor/pedidos/" + pedidoId
                        + "/fichas/" + fichaId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pedidoId").value(pedidoId))
                .andExpect(jsonPath("$.fichaTecnicaId").value(fichaId));
    }

    @Test
    void fecharPedidoComFichaVinculadaArquivaAFichaComEventoDevolucaoCompra() throws Exception {
        String token = token("AT15");
        long pedidoId = criarPedidoViaHttp(token);
        long fichaId = criarFichaViaHttp(token, "SN00147EFG");
        mockMvc.perform(post("/api/assistencia-tecnica/devolucao-fornecedor/pedidos/" + pedidoId
                        + "/fichas/" + fichaId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/assistencia-tecnica/devolucao-fornecedor/pedidos/" + pedidoId + "/fechar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"numeroNotaFiscal":700001,"serieNotaFiscal":"01",
                                 "tipoDocumento":"DC","codigoEvento":15,"usuario":"AT15"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fechado").value(true));

        FichaTecnica fichaRelida = fichaTecnicaRepository.findById(fichaId).orElseThrow();
        assertThat(fichaRelida.isArquivada()).isTrue();
        assertThat(fichaRelida.getStatusFicha()).isEqualTo(StatusFicha.ENCERRADA);
    }

    @Test
    void fecharPedidoJaFechadoRetorna422() throws Exception {
        String token = token("AT16");
        long pedidoId = criarPedidoViaHttp(token);
        String corpoFechamento = """
                {"numeroNotaFiscal":700002,"serieNotaFiscal":"01",
                 "tipoDocumento":"DC","codigoEvento":15,"usuario":"AT16"}
                """;
        mockMvc.perform(post("/api/assistencia-tecnica/devolucao-fornecedor/pedidos/" + pedidoId + "/fechar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpoFechamento))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/assistencia-tecnica/devolucao-fornecedor/pedidos/" + pedidoId + "/fechar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpoFechamento))
                .andExpect(status().isUnprocessableEntity());
    }
}
