package br.com.fastshop.gan.estoque.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.cadastros.domain.Empresa;
import br.com.fastshop.gan.cadastros.domain.EmpresaId;
import br.com.fastshop.gan.cadastros.domain.Usuario;
import br.com.fastshop.gan.cadastros.repository.EmpresaRepository;
import br.com.fastshop.gan.cadastros.repository.UsuarioRepository;
import br.com.fastshop.gan.cadastros.security.JwtService;
import br.com.fastshop.gan.estoque.domain.Estoque;
import br.com.fastshop.gan.estoque.domain.Produto;
import br.com.fastshop.gan.estoque.domain.ProdutoId;
import br.com.fastshop.gan.estoque.repository.EstoqueRepository;
import br.com.fastshop.gan.estoque.repository.MovimentoEstoqueRepository;
import br.com.fastshop.gan.estoque.repository.ProdutoRepository;
import br.com.fastshop.gan.estoque.repository.ReservaEstoqueRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Segunda leva de testes de comportamento de controller — {@code EstoqueController},
 * {@code ProdutoController}, {@code ReservaController}. Mesma disciplina de
 * {@code CadastrosControllerIT}: bate no endpoint via {@code MockMvc} e relê via repositório numa
 * chamada separada.
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@AutoConfigureMockMvc
@Transactional
class EstoqueControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private EmpresaRepository empresaRepository;

    @Autowired
    private ProdutoRepository produtoRepository;

    @Autowired
    private EstoqueRepository estoqueRepository;

    @Autowired
    private ReservaEstoqueRepository reservaEstoqueRepository;

    @Autowired
    private MovimentoEstoqueRepository movimentoEstoqueRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String token(String codigo, String grupo) {
        Usuario usuario = new Usuario();
        usuario.setCodigo(codigo);
        usuario.setNomeReal("Usuário " + codigo);
        usuario.setSenhaHash(passwordEncoder.encode("Senha@123"));
        usuario.setGrupo(grupo);
        usuario.setFilial("14");
        usuario.setDesligado(false);
        usuarioRepository.saveAndFlush(usuario);
        return jwtService.gerarToken(codigo);
    }

    private Empresa criarEmpresa(int codigo, String filial) {
        Empresa empresa = new Empresa();
        empresa.setId(new EmpresaId(codigo, filial));
        empresa.setNome("Filial de teste " + codigo);
        return empresaRepository.saveAndFlush(empresa);
    }

    private Produto criarProduto(String fabricante, String codigo) {
        Produto produto = new Produto();
        produto.setId(new ProdutoId(fabricante, codigo));
        produto.setDescricao("Produto de teste " + codigo);
        return produtoRepository.saveAndFlush(produto);
    }

    // ---- ProdutoController ----

    @Test
    void cadastrarProdutoComSucesso() throws Exception {
        String token = token("EST01", "LOGISTICA");

        mockMvc.perform(post("/api/produtos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fabricante":"95","codigo":"000000000101","descricao":"Produto IT"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").exists());

        assertThat(produtoRepository.findById(new ProdutoId("95", "000000000101"))).isPresent();
    }

    @Test
    void cadastrarProdutoDuplicadoRetorna422() throws Exception {
        criarProduto("95", "000000000102");
        String token = token("EST02", "LOGISTICA");

        mockMvc.perform(post("/api/produtos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fabricante":"95","codigo":"000000000102","descricao":"Duplicado"}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void buscarProdutoInexistenteRetorna422() throws Exception {
        String token = token("EST03", "LOGISTICA");

        mockMvc.perform(get("/api/produtos/95/000000000999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity());
    }

    // ---- EstoqueController ----

    @Test
    void registrarMovimentoDeEntradaCriaEstoqueEAtualizaSaldo() throws Exception {
        criarEmpresa(1, "14");
        criarProduto("95", "000000000201");
        String token = token("EST04", "LOGISTICA");

        String corpo = """
                {"empresaCodigo":1,"empresaFilial":"14","produtoFabricante":"95",
                 "produtoCodigo":"000000000201","tipo":"ENTRADA","quantidade":10.000,
                 "custoUnitario":50.00,"documentoReferencia":"NF001"}
                """;

        mockMvc.perform(post("/api/estoque/movimentos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipo").value("ENTRADA"));

        Estoque salvo = estoqueRepository.buscar(1, "14", "95", "000000000201").orElseThrow();
        assertThat(salvo.getQuantidadeAtual()).isEqualByComparingTo("10.000");
        assertThat(salvo.getCustoMedio()).isEqualByComparingTo("50.0000");
    }

    /**
     * Auditoria dedicada apontou este caso como possível repetição do padrão de
     * {@code ReservaController.liberar} (entidade lazy dereferenciada fora de transação, na
     * mensagem de erro de saldo negativo: {@code estoque.getProduto().getId().getSku()}/
     * {@code estoque.getEmpresa().getId().getFilial()}). Testado aqui de propósito com um
     * {@code Estoque} que já existe (carregado via {@code EstoqueRepository.buscar}, cujas
     * associações {@code produto}/{@code empresa} ficam como proxy lazy não inicializado) e
     * quebrando a transação de teste antes da segunda chamada — o caminho de "criar estoque novo"
     * (`buscarOuCriar`'s {@code orElseGet}) não conta, porque ali `produto`/`empresa` são
     * referências reais, não proxies. Resultado: {@code getId()} num proxy do Hibernate não
     * dispara inicialização (o identificador já é conhecido na criação do proxy) — passa mesmo
     * com a transação genuinamente quebrada, confirmando que este caso specific, apesar do aviso,
     * não é um bug real (mesmo raciocínio da baixa confiança dada pela auditoria a
     * {@code RegistroStatusAfController.registrar}).
     */
    @Test
    void registrarMovimentoDeSaidaQueEstouraSaldoContraEstoqueJaExistenteRetorna422() throws Exception {
        criarEmpresa(6, "14");
        criarProduto("95", "000000000205");
        String tokenSetup = token("EST10", "LOGISTICA");

        mockMvc.perform(post("/api/estoque/movimentos")
                        .header("Authorization", "Bearer " + tokenSetup)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"empresaCodigo":6,"empresaFilial":"14","produtoFabricante":"95",
                                 "produtoCodigo":"000000000205","tipo":"ENTRADA","quantidade":5.000,
                                 "custoUnitario":10.00}
                                """))
                .andExpect(status().isOk());

        TestTransaction.flagForCommit();
        TestTransaction.end();
        try {
            mockMvc.perform(post("/api/estoque/movimentos")
                            .header("Authorization", "Bearer " + tokenSetup)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"empresaCodigo":6,"empresaFilial":"14","produtoFabricante":"95",
                                     "produtoCodigo":"000000000205","tipo":"SAIDA","quantidade":999.000}
                                    """))
                    .andExpect(status().isUnprocessableEntity());
        } finally {
            if (!TestTransaction.isActive()) {
                TestTransaction.start();
            }
            movimentoEstoqueRepository.deleteAll(
                    movimentoEstoqueRepository.findAll().stream()
                            .filter(m -> "000000000205".equals(m.getEstoque().getProduto().getId().getCodigo()))
                            .toList());
            estoqueRepository.buscar(6, "14", "95", "000000000205").ifPresent(estoqueRepository::delete);
            produtoRepository.deleteById(new ProdutoId("95", "000000000205"));
            empresaRepository.deleteById(new EmpresaId(6, "14"));
            usuarioRepository.deleteById("EST10");
            TestTransaction.flagForCommit();
            TestTransaction.end();
        }
    }

    @Test
    void registrarMovimentoDeSaidaQueEstouraSaldoRetorna422() throws Exception {
        criarEmpresa(2, "14");
        criarProduto("95", "000000000202");
        String token = token("EST05", "LOGISTICA");

        String corpo = """
                {"empresaCodigo":2,"empresaFilial":"14","produtoFabricante":"95",
                 "produtoCodigo":"000000000202","tipo":"SAIDA","quantidade":5.000}
                """;

        mockMvc.perform(post("/api/estoque/movimentos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void consultarSaldoInexistenteRetorna422() throws Exception {
        String token = token("EST06", "VENDEDOR");

        mockMvc.perform(get("/api/estoque/9/99/95/000000000999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity());
    }

    // ---- ReservaController ----

    /**
     * {@code ReservaController.liberar} busca a {@link br.com.fastshop.gan.estoque.domain.ReservaEstoque}
     * via {@code reservaEstoqueRepository.findById} (fora de transação — entidade desanexada, já
     * que {@code spring.jpa.open-in-view=false}) e passa direto para
     * {@code ReservaEstoqueService#liberar}, que acessa {@code reserva.getEstoque()} — associação
     * {@code @ManyToOne(fetch = LAZY)}.
     *
     * <p><b>Cuidado metodológico</b> (ver Javadoc equivalente em
     * {@code CadastrosControllerIT#bloquearPersisteOBloqueioDeVerdade}): com a classe de teste sob
     * {@code @Transactional}, a chamada a {@code /liberar} participaria da mesma transação/sessão
     * física já aberta pelo teste, então o proxy lazy de {@code estoque} nunca ficaria de fato
     * desanexado — mascarando tanto um eventual {@code LazyInitializationException} quanto uma
     * mutação não persistida. Por isso a transação de teste é encerrada antes da chamada de
     * liberação (as chamadas de setup — criar saldo e reservar — não precisam desse cuidado, já
     * que {@code MovimentoEstoqueService}/{@code ReservaEstoqueService#reservar} já são
     * {@code @Transactional} com {@code save} explícito, verificado por leitura de código).
     */
    @Test
    void reservarEDepoisLiberarPersisteDeVerdade() throws Exception {
        criarEmpresa(3, "14");
        criarProduto("95", "000000000203");
        String tokenLogistica = token("EST07", "LOGISTICA");

        // precisa de saldo antes de reservar
        mockMvc.perform(post("/api/estoque/movimentos")
                        .header("Authorization", "Bearer " + tokenLogistica)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"empresaCodigo":3,"empresaFilial":"14","produtoFabricante":"95",
                                 "produtoCodigo":"000000000203","tipo":"ENTRADA","quantidade":20.000,
                                 "custoUnitario":10.00}
                                """))
                .andExpect(status().isOk());

        String corpoReserva = """
                {"empresaCodigo":3,"empresaFilial":"14","produtoFabricante":"95",
                 "produtoCodigo":"000000000203","quantidade":7.000,"referenciaPedido":"PED-IT-1"}
                """;

        String respostaReserva = mockMvc.perform(post("/api/estoque/reservas")
                        .header("Authorization", "Bearer " + tokenLogistica)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpoReserva))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        JsonNode json = objectMapper.readTree(respostaReserva);
        long reservaId = json.get("id").asLong();

        Estoque apoReservar = estoqueRepository.buscar(3, "14", "95", "000000000203").orElseThrow();
        assertThat(apoReservar.getQuantidadeReservada()).isEqualByComparingTo("7.000");

        TestTransaction.flagForCommit();
        TestTransaction.end();
        try {
            mockMvc.perform(post("/api/estoque/reservas/" + reservaId + "/liberar")
                            .header("Authorization", "Bearer " + tokenLogistica))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.liberada").value(true));

            TestTransaction.start();
            Estoque aposLiberar = estoqueRepository.buscar(3, "14", "95", "000000000203").orElseThrow();
            assertThat(aposLiberar.getQuantidadeReservada()).isEqualByComparingTo("0.000");
        } finally {
            if (!TestTransaction.isActive()) {
                TestTransaction.start();
            }
            reservaEstoqueRepository.deleteById(reservaId);
            movimentoEstoqueRepository.deleteAll(
                    movimentoEstoqueRepository.findAll().stream()
                            .filter(m -> m.getEstoque().getId().equals(apoReservar.getId()))
                            .toList());
            estoqueRepository.deleteById(apoReservar.getId());
            produtoRepository.deleteById(new ProdutoId("95", "000000000203"));
            empresaRepository.deleteById(new EmpresaId(3, "14"));
            usuarioRepository.deleteById("EST07");
            TestTransaction.flagForCommit();
            TestTransaction.end();
        }
    }

    @Test
    void reservarComSaldoInsuficienteRetorna422() throws Exception {
        criarEmpresa(4, "14");
        criarProduto("95", "000000000204");
        String token = token("EST08", "LOGISTICA");

        mockMvc.perform(post("/api/estoque/reservas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"empresaCodigo":4,"empresaFilial":"14","produtoFabricante":"95",
                                 "produtoCodigo":"000000000204","quantidade":3.000}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void liberarReservaInexistenteRetorna422() throws Exception {
        String token = token("EST09", "LOGISTICA");

        mockMvc.perform(post("/api/estoque/reservas/999999/liberar")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity());
    }
}
