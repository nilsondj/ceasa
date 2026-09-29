package br.com.fastshop.gan.catalogo.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.cadastros.domain.Usuario;
import br.com.fastshop.gan.cadastros.repository.UsuarioRepository;
import br.com.fastshop.gan.cadastros.security.JwtService;
import br.com.fastshop.gan.catalogo.repository.CodigoBarrasRepository;
import br.com.fastshop.gan.estoque.domain.Produto;
import br.com.fastshop.gan.estoque.domain.ProdutoId;
import br.com.fastshop.gan.estoque.repository.ProdutoRepository;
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
 * Testes de comportamento de negócio para {@code CodigoBarrasController},
 * {@code CadastroProdutoValidacaoController} e {@code ProdutoCicloVidaController} — os três
 * controllers restantes do módulo Catálogo sem nenhuma cobertura de {@code MockMvc}. Nenhum
 * risco do padrão de entidade desanexada: {@code Produto} não tem nenhuma associação (só
 * {@code @EmbeddedId} + colunas escalares), e {@code ProdutoService#buscar} sempre retorna a
 * entidade já totalmente carregada (nunca um proxy lazy), então passá-la entre o controller e um
 * segundo método {@code @Transactional} nunca dispara {@code LazyInitializationException} —
 * mesmo raciocínio que já descartou {@code EstoqueController} nesse padrão. Por isso, sem
 * {@code TestTransaction}.
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@AutoConfigureMockMvc
@Transactional
class CatalogoControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private ProdutoRepository produtoRepository;

    @Autowired
    private CodigoBarrasRepository codigoBarrasRepository;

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

    private Produto criarProduto(String fabricante, String codigo) {
        Produto produto = new Produto();
        produto.setId(new ProdutoId(fabricante, codigo));
        produto.setDescricao("Produto de teste " + fabricante + codigo);
        return produtoRepository.saveAndFlush(produto);
    }

    // ---- CodigoBarrasController ----

    @Test
    void cadastrarComEanValidoPersisteDeVerdade() throws Exception {
        String token = token("CAT01");
        criarProduto("AA", "000001");

        String resposta = mockMvc.perform(post("/api/catalogo/codigos-barras")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"produtoFabricante":"AA","produtoCodigo":"000001","codigoEan":"7899999900018"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.produtoSku").value("AA000001"))
                .andExpect(jsonPath("$.codigoEan").value("7899999900018"))
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(resposta).get("id").asLong();

        assertThat(codigoBarrasRepository.findById(id)).isPresent();
    }

    @Test
    void cadastrarComEanComDigitoVerificadorInvalidoRetorna422() throws Exception {
        String token = token("CAT02");
        criarProduto("AA", "000002");

        mockMvc.perform(post("/api/catalogo/codigos-barras")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"produtoFabricante":"AA","produtoCodigo":"000002","codigoEan":"7899999900017"}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void cadastrarComTrezeZerosRetorna422() throws Exception {
        String token = token("CAT03");
        criarProduto("AA", "000003");

        mockMvc.perform(post("/api/catalogo/codigos-barras")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"produtoFabricante":"AA","produtoCodigo":"000003","codigoEan":"0000000000000"}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void cadastrarComEanJaUsadoPorOutroProdutoRetorna422() throws Exception {
        String token = token("CAT04");
        criarProduto("AA", "000004");
        criarProduto("AA", "000005");
        mockMvc.perform(post("/api/catalogo/codigos-barras")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"produtoFabricante":"AA","produtoCodigo":"000004","codigoEan":"7899999900018"}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/catalogo/codigos-barras")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"produtoFabricante":"AA","produtoCodigo":"000005","codigoEan":"7899999900018"}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void cadastrarComProdutoJaTendoOutroEanRetorna422() throws Exception {
        String token = token("CAT05");
        criarProduto("AA", "000006");
        mockMvc.perform(post("/api/catalogo/codigos-barras")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"produtoFabricante":"AA","produtoCodigo":"000006","codigoEan":"7899999900018"}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/catalogo/codigos-barras")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"produtoFabricante":"AA","produtoCodigo":"000006","codigoEan":"7899999900025"}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void cadastrarComProdutoInexistenteRetorna422() throws Exception {
        String token = token("CAT06");

        mockMvc.perform(post("/api/catalogo/codigos-barras")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"produtoFabricante":"ZZ","produtoCodigo":"999999","codigoEan":"7899999900017"}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    // ---- CadastroProdutoValidacaoController ----

    @Test
    void validarPayloadCompletoEValidoNaoRetornaViolacoes() throws Exception {
        String token = token("CAT07");

        mockMvc.perform(post("/api/catalogo/validacao-cadastro")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigoLinha":"01","codigoTipo":"TV","skuFabricante":"AA",
                                 "skuCodigo":"000001","codigoEan":"7899999900017",
                                 "nomeProduto":"Televisor 55 polegadas","codigoMarca":"SG",
                                 "origem":"0","nacionalidade":"N","substituido":"N",
                                 "aliquotaIcms":18,"aliquotaIpi":5,"aliquotaPisCofins":9.25,
                                 "importadoSobEncomenda":"N","usaCaixaMaster":"N",
                                 "quantidadeCaixasMaster":0,"ativo":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void validarPayloadVazioRetornaMultiplasViolacoes() throws Exception {
        String token = token("CAT08");

        String resposta = mockMvc.perform(post("/api/catalogo/validacao-cadastro")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var violacoes = objectMapper.readTree(resposta);
        assertThat(violacoes.isArray()).isTrue();
        assertThat(violacoes.size()).isGreaterThan(5);
    }

    @Test
    void validarSubstituidoSemProdutoSubstitutoRetornaViolacao0013() throws Exception {
        String token = token("CAT09");

        String resposta = mockMvc.perform(post("/api/catalogo/validacao-cadastro")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigoLinha":"01","codigoTipo":"TV","skuFabricante":"AA",
                                 "skuCodigo":"000001","codigoEan":"7899999900017",
                                 "nomeProduto":"Televisor","codigoMarca":"SG",
                                 "origem":"0","nacionalidade":"N","substituido":"S",
                                 "aliquotaIcms":18,"aliquotaIpi":5,"aliquotaPisCofins":9.25,
                                 "importadoSobEncomenda":"N","usaCaixaMaster":"N",
                                 "quantidadeCaixasMaster":0,"ativo":true}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(resposta).contains("\"0013\"");
    }

    @Test
    void validarImportadoSobEncomendaComNacionalidadeNacionalRetornaViolacao0104() throws Exception {
        String token = token("CAT10");

        String resposta = mockMvc.perform(post("/api/catalogo/validacao-cadastro")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigoLinha":"01","codigoTipo":"TV","skuFabricante":"AA",
                                 "skuCodigo":"000001","codigoEan":"7899999900017",
                                 "nomeProduto":"Televisor","codigoMarca":"SG",
                                 "origem":"0","nacionalidade":"N","substituido":"N",
                                 "aliquotaIcms":18,"aliquotaIpi":5,"aliquotaPisCofins":9.25,
                                 "importadoSobEncomenda":"S","usaCaixaMaster":"N",
                                 "quantidadeCaixasMaster":0,"ativo":true}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(resposta).contains("\"0104\"");
    }

    @Test
    void validarMaisDeOitoCaixasMasterRetornaViolacao0108() throws Exception {
        String token = token("CAT11");

        String resposta = mockMvc.perform(post("/api/catalogo/validacao-cadastro")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigoLinha":"01","codigoTipo":"TV","skuFabricante":"AA",
                                 "skuCodigo":"000001","codigoEan":"7899999900017",
                                 "nomeProduto":"Televisor","codigoMarca":"SG",
                                 "origem":"0","nacionalidade":"N","substituido":"N",
                                 "aliquotaIcms":18,"aliquotaIpi":5,"aliquotaPisCofins":9.25,
                                 "importadoSobEncomenda":"N","usaCaixaMaster":"S",
                                 "quantidadeCaixasMaster":9,"ativo":true}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(resposta).contains("\"0108\"");
    }

    // ---- ProdutoCicloVidaController ----

    @Test
    void marcarForaDeLinhaComSucessoPersisteDeVerdade() throws Exception {
        String token = token("CAT12");
        criarProduto("BB", "000001");

        mockMvc.perform(post("/api/catalogo/produtos/BB/000001/fora-de-linha")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuProdutoSubstituto":"BB000002"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.foraDeLinha").value(true))
                .andExpect(jsonPath("$.skuProdutoSubstituto").value("BB000002"));

        Produto relido = produtoRepository.findById(new ProdutoId("BB", "000001")).orElseThrow();
        assertThat(relido.isForaDeLinha()).isTrue();
        assertThat(relido.getDataForaDeLinha()).isEqualTo(java.time.LocalDate.now());
    }

    @Test
    void marcarForaDeLinhaDuasVezesComSubstitutoNaSegundaRetorna422() throws Exception {
        String token = token("CAT13");
        criarProduto("BB", "000003");

        mockMvc.perform(post("/api/catalogo/produtos/BB/000003/fora-de-linha")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuProdutoSubstituto":"BB000004"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/catalogo/produtos/BB/000003/fora-de-linha")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuProdutoSubstituto":"BB000005"}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void reverterForaDeLinhaLimpaOsCamposEPersisteDeVerdade() throws Exception {
        String token = token("CAT14");
        Produto produto = criarProduto("BB", "000006");
        produto.setForaDeLinha(true);
        produto.setDataForaDeLinha(java.time.LocalDate.now());
        produto.setSkuProdutoSubstituto("BB000007");
        produtoRepository.saveAndFlush(produto);

        mockMvc.perform(post("/api/catalogo/produtos/BB/000006/fora-de-linha/reverter")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.foraDeLinha").value(false))
                .andExpect(jsonPath("$.skuProdutoSubstituto").doesNotExist());

        Produto relido = produtoRepository.findById(new ProdutoId("BB", "000006")).orElseThrow();
        assertThat(relido.isForaDeLinha()).isFalse();
        assertThat(relido.getDataForaDeLinha()).isNull();
        assertThat(relido.getSkuProdutoSubstituto()).isNull();
    }

    @Test
    void reativarSubstituidoComProdutoJaAtivoRetorna422() throws Exception {
        String token = token("CAT15");
        criarProduto("BB", "000008");

        mockMvc.perform(post("/api/catalogo/produtos/BB/000008/reativar-substituido")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void reativarSubstituidoComSucessoNaoAlteraForaDeLinhaEPersisteDeVerdade() throws Exception {
        String token = token("CAT16");
        Produto produto = criarProduto("BB", "000009");
        produto.setSubstituido(true);
        produto.setForaDeLinha(true);
        produtoRepository.saveAndFlush(produto);

        mockMvc.perform(post("/api/catalogo/produtos/BB/000009/reativar-substituido")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.substituido").value(false))
                .andExpect(jsonPath("$.foraDeLinha").value(true));

        Produto relido = produtoRepository.findById(new ProdutoId("BB", "000009")).orElseThrow();
        assertThat(relido.isSubstituido()).isFalse();
        assertThat(relido.isForaDeLinha()).isTrue();
    }

    @Test
    void bloqueioPedidoAntecipadoComStatusDoisLigaOBloqueioEPersisteDeVerdade() throws Exception {
        String token = token("CAT17");
        criarProduto("BB", "000010");

        mockMvc.perform(post("/api/catalogo/produtos/BB/000010/bloqueio-pedido-antecipado")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"statusDisponibilidadeFornecedor":2}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bloqueioPedidoAntecipado").value(true));

        Produto relido = produtoRepository.findById(new ProdutoId("BB", "000010")).orElseThrow();
        assertThat(relido.isBloqueioPedidoAntecipado()).isTrue();
    }

    @Test
    void bloqueioPedidoAntecipadoComStatusDiferenteDeDoisDesligaOBloqueio() throws Exception {
        String token = token("CAT18");
        Produto produto = criarProduto("BB", "000011");
        produto.setBloqueioPedidoAntecipado(true);
        produtoRepository.saveAndFlush(produto);

        mockMvc.perform(post("/api/catalogo/produtos/BB/000011/bloqueio-pedido-antecipado")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"statusDisponibilidadeFornecedor":1}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bloqueioPedidoAntecipado").value(false));
    }

    @Test
    void marcarForaDeLinhaDeProdutoInexistenteRetorna422() throws Exception {
        String token = token("CAT19");

        mockMvc.perform(post("/api/catalogo/produtos/ZZ/999999/fora-de-linha")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnprocessableEntity());
    }
}
