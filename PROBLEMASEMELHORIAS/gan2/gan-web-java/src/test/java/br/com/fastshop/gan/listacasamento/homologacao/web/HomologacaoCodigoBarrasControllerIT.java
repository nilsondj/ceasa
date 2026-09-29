package br.com.fastshop.gan.listacasamento.homologacao.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.cadastros.domain.Usuario;
import br.com.fastshop.gan.cadastros.repository.UsuarioRepository;
import br.com.fastshop.gan.cadastros.security.JwtService;
import br.com.fastshop.gan.listacasamento.homologacao.domain.FichaHomologacao;
import br.com.fastshop.gan.listacasamento.homologacao.domain.RegistroCodigoBarras;
import br.com.fastshop.gan.listacasamento.homologacao.repository.FichaHomologacaoRepository;
import br.com.fastshop.gan.listacasamento.homologacao.repository.RegistroCodigoBarrasRepository;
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
 * Testes de comportamento de negócio para {@code FichaHomologacaoController} e
 * {@code RegistroCodigoBarrasController} — fecham, junto com {@code RegistroStatusAfIT}, o módulo
 * Lista de Casamento (homologação/integração). Nenhuma das entidades ({@code FichaHomologacao}/
 * {@code RegistroCodigoBarras}) tem qualquer associação, então não há risco do padrão de entidade
 * desanexada; foco em regra de negócio, sem {@code TestTransaction}.
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@AutoConfigureMockMvc
@Transactional
class HomologacaoCodigoBarrasControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private FichaHomologacaoRepository fichaHomologacaoRepository;

    @Autowired
    private RegistroCodigoBarrasRepository registroCodigoBarrasRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String token(String codigo) {
        Usuario usuario = new Usuario();
        usuario.setCodigo(codigo);
        usuario.setNomeReal("Usuário " + codigo);
        usuario.setSenhaHash(passwordEncoder.encode("Senha@123"));
        usuario.setGrupo("CATALOGO");
        usuario.setFilial("14");
        usuario.setDesligado(false);
        usuarioRepository.saveAndFlush(usuario);
        return jwtService.gerarToken(codigo);
    }

    private long criarFicha(boolean elegivelMpDoBem) {
        FichaHomologacao ficha = new FichaHomologacao();
        ficha.setCodigoProduto("PROD001");
        ficha.setElegivelMpDoBem(elegivelMpDoBem);
        return fichaHomologacaoRepository.saveAndFlush(ficha).getId();
    }

    // ---- FichaHomologacaoController ----

    @Test
    void aprovarComercialComSucessoPersisteDeVerdade() throws Exception {
        String token = token("HCB01");
        long id = criarFicha(false);

        mockMvc.perform(post("/api/lista-casamento/fichas-homologacao/" + id + "/aprovar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipo":"COMERCIAL","autorizado":true,"mdmAtivo":false,
                                 "camposObrigatoriosPreenchidos":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usuarioAprovacaoComercial").value("HCB01"));

        FichaHomologacao relida = fichaHomologacaoRepository.findById(id).orElseThrow();
        assertThat(relida.getDataAprovacaoComercial()).isNotNull();
    }

    @Test
    void aprovarComMdmAtivoRetorna422() throws Exception {
        String token = token("HCB02");
        long id = criarFicha(false);

        mockMvc.perform(post("/api/lista-casamento/fichas-homologacao/" + id + "/aprovar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipo":"COMERCIAL","autorizado":true,"mdmAtivo":true,
                                 "camposObrigatoriosPreenchidos":true}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void aprovarComCamposObrigatoriosNaoPreenchidosRetorna422() throws Exception {
        String token = token("HCB03");
        long id = criarFicha(false);

        mockMvc.perform(post("/api/lista-casamento/fichas-homologacao/" + id + "/aprovar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipo":"CADASTRO","autorizado":true,"mdmAtivo":false,
                                 "camposObrigatoriosPreenchidos":false}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void aprovarContabilRegistraIncentivoMpDoBemEPersisteDeVerdade() throws Exception {
        String token = token("HCB04");
        long id = criarFicha(true);

        mockMvc.perform(post("/api/lista-casamento/fichas-homologacao/" + id + "/aprovar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipo":"CONTABIL","autorizado":true,"mdmAtivo":false,
                                 "camposObrigatoriosPreenchidos":true,"incentivoMpDoBem":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incentivoMpDoBem").value(true));

        FichaHomologacao relida = fichaHomologacaoRepository.findById(id).orElseThrow();
        assertThat(relida.getUsuarioAprovacaoContabil()).isEqualTo("HCB04");
    }

    @Test
    void aprovarMesmoTipoDuasVezesNaoSobrescreveAPrimeiraAprovacao() throws Exception {
        String token = token("HCB05");
        long id = criarFicha(false);
        mockMvc.perform(post("/api/lista-casamento/fichas-homologacao/" + id + "/aprovar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipo":"FINANCEIRA","autorizado":true,"mdmAtivo":false,
                                 "camposObrigatoriosPreenchidos":true}
                                """))
                .andExpect(status().isOk());

        String token2 = token("HCB06");
        mockMvc.perform(post("/api/lista-casamento/fichas-homologacao/" + id + "/aprovar")
                        .header("Authorization", "Bearer " + token2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipo":"FINANCEIRA","autorizado":true,"mdmAtivo":false,
                                 "camposObrigatoriosPreenchidos":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usuarioAprovacaoFinanceira").value("HCB05"));
    }

    // ---- RegistroCodigoBarrasController ----

    @Test
    void cadastrarComSucessoPersisteDeVerdade() throws Exception {
        String token = token("HCB07");

        String resposta = mockMvc.perform(post("/api/lista-casamento/codigos-barras")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigoProduto":"PROD002","codigoBarraComercial":"7891234500002",
                                 "tipoBarra":1,"reetiquetado":false,"usuario":"HCB07","mdmAtivo":false}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(resposta).get("id").asLong();

        assertThat(registroCodigoBarrasRepository.findById(id)).isPresent();
    }

    @Test
    void cadastrarComMdmAtivoRetorna422() throws Exception {
        String token = token("HCB08");

        mockMvc.perform(post("/api/lista-casamento/codigos-barras")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigoProduto":"PROD003","codigoBarraComercial":"7891234500003",
                                 "reetiquetado":false,"usuario":"HCB08","mdmAtivo":true}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void cadastrarComProdutoJaCadastradoRetorna422() throws Exception {
        String token = token("HCB09");
        mockMvc.perform(post("/api/lista-casamento/codigos-barras")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigoProduto":"PROD004","codigoBarraComercial":"7891234500004",
                                 "reetiquetado":false,"usuario":"HCB09","mdmAtivo":false}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/lista-casamento/codigos-barras")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigoProduto":"PROD004","codigoBarraComercial":"7891234500005",
                                 "reetiquetado":false,"usuario":"HCB09","mdmAtivo":false}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void cadastrarAplicaPrecedenciaDoCodigoBarraFastShopSobreOComercial() throws Exception {
        String token = token("HCB10");

        String resposta = mockMvc.perform(post("/api/lista-casamento/codigos-barras")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigoProduto":"PROD005","codigoBarraComercial":"7891234500006",
                                 "codigoBarraFastShop":"7899999900001","reetiquetado":false,
                                 "usuario":"HCB10","mdmAtivo":false}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigoBarraComercial").value("7899999900001"))
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(resposta).get("id").asLong();

        RegistroCodigoBarras relido = registroCodigoBarrasRepository.findById(id).orElseThrow();
        assertThat(relido.getCodigoBarraComercial()).isEqualTo("7899999900001");
    }

    private long criarRegistroBarras(String codigoProduto, String comercial, String original, boolean reetiquetado) {
        RegistroCodigoBarras registro = new RegistroCodigoBarras();
        registro.setCodigoProduto(codigoProduto);
        registro.setCodigoBarraComercial(comercial);
        registro.setCodigoBarraOriginalFabricante(original);
        registro.setReetiquetado(reetiquetado);
        return registroCodigoBarrasRepository.saveAndFlush(registro).getId();
    }

    @Test
    void resolverEanReetiquetadoParaPedidoDeCompraRetornaOOriginal() throws Exception {
        String token = token("HCB11");
        long id = criarRegistroBarras("PROD006", "7891234500007", "7891234500099", true);

        mockMvc.perform(get("/api/lista-casamento/codigos-barras/" + id + "/ean")
                        .header("Authorization", "Bearer " + token)
                        .param("paraPedidoCompra", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value("7891234500099"));
    }

    @Test
    void resolverEanSemReetiquetadoRetornaOComercial() throws Exception {
        String token = token("HCB12");
        long id = criarRegistroBarras("PROD007", "7891234500008", null, false);

        mockMvc.perform(get("/api/lista-casamento/codigos-barras/" + id + "/ean")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value("7891234500008"));
    }

    @Test
    void resolverEanDeRegistroInexistenteRetorna422() throws Exception {
        String token = token("HCB13");

        mockMvc.perform(get("/api/lista-casamento/codigos-barras/999999/ean")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity());
    }
}
