package br.com.fastshop.gan.cadastros.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.blankOrNullString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.cadastros.domain.CepEndereco;
import br.com.fastshop.gan.cadastros.domain.Pessoa;
import br.com.fastshop.gan.cadastros.domain.StatusCadastro;
import br.com.fastshop.gan.cadastros.domain.TipoPessoa;
import br.com.fastshop.gan.cadastros.domain.Usuario;
import br.com.fastshop.gan.cadastros.repository.CepEnderecoRepository;
import br.com.fastshop.gan.cadastros.repository.HistoricoSenhaRepository;
import br.com.fastshop.gan.cadastros.repository.PessoaRepository;
import br.com.fastshop.gan.cadastros.repository.UsuarioRepository;
import br.com.fastshop.gan.cadastros.security.JwtService;
import java.time.LocalDate;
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
 * Primeira leva de testes de comportamento de controller (não só autorização, já coberta por
 * {@code SecurityConfigIT}) — {@code AutenticacaoController}, {@code CepController},
 * {@code PessoaController}, {@code UsuarioController}. Bate no endpoint real via
 * {@code MockMvc} e relê via repositório depois, em vez de confiar só na resposta HTTP — foi essa
 * releitura que achou o bug corrigido em {@link #bloquearPersisteOBloqueioDeVerdade()} (ver
 * histórico do commit).
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@AutoConfigureMockMvc
@Transactional
class CadastrosControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PessoaRepository pessoaRepository;

    @Autowired
    private CepEnderecoRepository cepEnderecoRepository;

    @Autowired
    private HistoricoSenhaRepository historicoSenhaRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String criarUsuarioEObterToken(String codigo, String grupo, String senha) {
        Usuario usuario = new Usuario();
        usuario.setCodigo(codigo);
        usuario.setNomeReal("Usuário " + codigo);
        usuario.setSenhaHash(passwordEncoder.encode(senha));
        usuario.setGrupo(grupo);
        usuario.setFilial("14");
        usuario.setDesligado(false);
        usuarioRepository.saveAndFlush(usuario);
        return jwtService.gerarToken(codigo);
    }

    // ---- AutenticacaoController ----

    @Test
    void loginComCredenciaisValidasRetornaTokenERegistraAcesso() throws Exception {
        criarUsuarioEObterToken("LOGIN01", "VENDEDOR", "SenhaValida@1");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigoUsuario":"LOGIN01","senha":"SenhaValida@1"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipo").value("Bearer"))
                .andExpect(jsonPath("$.token").value(not(blankOrNullString())));

        assertThat(usuarioRepository.findById("LOGIN01").orElseThrow().getDataUltimoAcesso()).isNotNull();
    }

    @Test
    void loginComSenhaErradaRetorna401() throws Exception {
        criarUsuarioEObterToken("LOGIN02", "VENDEDOR", "SenhaValida@1");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigoUsuario":"LOGIN02","senha":"senhaErrada"}
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginComCampoEmBrancoRetorna400() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigoUsuario":"","senha":""}
                                """))
                .andExpect(status().isBadRequest());
    }

    // ---- CepController ----

    @Test
    void buscarCepEncontradoRetorna200() throws Exception {
        CepEndereco endereco = new CepEndereco();
        endereco.setCep("01310100");
        endereco.setLogradouro("Avenida Paulista");
        endereco.setBairro("Bela Vista");
        endereco.setCidadeNome("São Paulo");
        endereco.setUf("SP");
        cepEnderecoRepository.saveAndFlush(endereco);

        mockMvc.perform(get("/api/cep/01310-100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.logradouro").value("Avenida Paulista"))
                .andExpect(jsonPath("$.uf").value("SP"));
    }

    @Test
    void buscarCepNaoEncontradoRetorna422() throws Exception {
        mockMvc.perform(get("/api/cep/99999999"))
                .andExpect(status().isUnprocessableEntity());
    }

    // ---- PessoaController ----

    @Test
    void cadastrarPessoaComSucessoPersisteDeVerdade() throws Exception {
        String token = criarUsuarioEObterToken("VEND01", "VENDEDOR", "SenhaValida@1");
        String corpo = """
                {"codigo":"CLIIT001","nome":"Cliente Integração","cpfCnpj":"11144477735",
                 "tipoPessoa":"FISICA"}
                """;

        mockMvc.perform(post("/api/pessoas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigo").value("CLIIT001"))
                .andExpect(jsonPath("$.statusCadastro").value("ATIVO"));

        Pessoa salva = pessoaRepository.findById("CLIIT001").orElseThrow();
        assertThat(salva.getUsuarioCadastro()).isEqualTo("VEND01");
        assertThat(salva.getDataCadastro()).isEqualTo(LocalDate.now());
    }

    @Test
    void cadastrarPessoaComCpfJaCadastradoRetorna422() throws Exception {
        Pessoa existente = new Pessoa();
        existente.setCodigo("CLIIT002");
        existente.setNome("Já Cadastrado");
        existente.setCpfCnpj("11144477735");
        existente.setTipoPessoa(TipoPessoa.FISICA);
        existente.setDataCadastro(LocalDate.now());
        pessoaRepository.saveAndFlush(existente);

        String token = criarUsuarioEObterToken("VEND02", "VENDEDOR", "SenhaValida@1");
        String corpo = """
                {"codigo":"CLIIT003","nome":"Outro Nome","cpfCnpj":"11144477735",
                 "tipoPessoa":"FISICA"}
                """;

        mockMvc.perform(post("/api/pessoas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void cadastrarPessoaComCpfInvalidoRetorna400() throws Exception {
        String token = criarUsuarioEObterToken("VEND03", "VENDEDOR", "SenhaValida@1");
        String corpo = """
                {"codigo":"CLIIT004","nome":"CPF Inválido","cpfCnpj":"11111111111",
                 "tipoPessoa":"FISICA"}
                """;

        mockMvc.perform(post("/api/pessoas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo))
                .andExpect(status().isBadRequest());
    }

    @Test
    void buscarPessoaInexistenteRetorna422() throws Exception {
        String token = criarUsuarioEObterToken("VEND04", "VENDEDOR", "SenhaValida@1");

        mockMvc.perform(get("/api/pessoas/NAO_EXISTE")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity());
    }

    /**
     * Regressão do bug corrigido nesta mesma leva: {@code PessoaController.bloquear} mutava a
     * {@link Pessoa} retornada por {@code buscarPorCodigo} (não-{@code @Transactional}, portanto
     * já desanexada) sem nenhum {@code save} explícito — a API respondia 200 com o corpo "certo",
     * mas nada era gravado. Corrigido movendo a transação para {@code PessoaService.bloquear}.
     *
     * <p><b>Cuidado metodológico</b>: com a classe de teste inteira sob {@code @Transactional}, o
     * método HTTP e a releitura via repositório participariam da mesma transação física já aberta
     * pelo teste (propagação {@code REQUIRED} entra na transação ambiente) — a entidade nunca
     * ficaria de fato desanexada, e o dirty-checking do Hibernate mascararia o bug mesmo sem o
     * {@code save} explícito no código de produção (confirmado empiricamente: este teste passava
     * contra o código antigo, sem a correção). Por isso este teste encerra a transação de teste
     * antes da chamada HTTP ({@link TestTransaction#end()}) e abre uma nova só para a releitura —
     * assim a chamada HTTP roda em transações genuinamente separadas, igual em produção.
     */
    @Test
    void bloquearPersisteOBloqueioDeVerdade() throws Exception {
        Pessoa pessoa = new Pessoa();
        pessoa.setCodigo("CLIIT005");
        pessoa.setNome("Cliente a Bloquear");
        pessoa.setCpfCnpj("11144477735");
        pessoa.setTipoPessoa(TipoPessoa.FISICA);
        pessoa.setDataCadastro(LocalDate.now());
        pessoaRepository.saveAndFlush(pessoa);
        String token = criarUsuarioEObterToken("GER01", "GERENTE", "SenhaValida@1");

        TestTransaction.flagForCommit();
        TestTransaction.end();
        try {
            mockMvc.perform(post("/api/pessoas/CLIIT005/bloquear")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"motivo":"Suspeita de fraude"}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.statusCadastro").value("BLOQUEADO_MANUAL"));

            TestTransaction.start();
            Pessoa relida = pessoaRepository.findById("CLIIT005").orElseThrow();
            assertThat(relida.getStatusCadastro()).isEqualTo(StatusCadastro.BLOQUEADO_MANUAL);
            assertThat(relida.getMotivoBloqueio()).contains("Suspeita de fraude");
        } finally {
            if (!TestTransaction.isActive()) {
                TestTransaction.start();
            }
            pessoaRepository.deleteById("CLIIT005");
            usuarioRepository.deleteById("GER01");
            TestTransaction.flagForCommit();
            TestTransaction.end();
        }
    }

    /** Mesmo cuidado metodológico de {@link #bloquearPersisteOBloqueioDeVerdade()}. */
    @Test
    void desbloquearPersisteDeVerdadeEVoltaParaAtivo() throws Exception {
        Pessoa pessoa = new Pessoa();
        pessoa.setCodigo("CLIIT006");
        pessoa.setNome("Cliente a Desbloquear");
        pessoa.setCpfCnpj("11144477735");
        pessoa.setTipoPessoa(TipoPessoa.FISICA);
        pessoa.setDataCadastro(LocalDate.now());
        pessoa.setStatusCadastro(StatusCadastro.BLOQUEADO_MANUAL);
        pessoa.setMotivoBloqueio("Bloqueio anterior");
        pessoaRepository.saveAndFlush(pessoa);
        String token = criarUsuarioEObterToken("GER02", "GERENTE", "SenhaValida@1");

        TestTransaction.flagForCommit();
        TestTransaction.end();
        try {
            mockMvc.perform(post("/api/pessoas/CLIIT006/desbloquear")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.statusCadastro").value("ATIVO"));

            TestTransaction.start();
            Pessoa relida = pessoaRepository.findById("CLIIT006").orElseThrow();
            assertThat(relida.getStatusCadastro()).isEqualTo(StatusCadastro.ATIVO);
            assertThat(relida.getMotivoBloqueio()).isNull();
        } finally {
            if (!TestTransaction.isActive()) {
                TestTransaction.start();
            }
            pessoaRepository.deleteById("CLIIT006");
            usuarioRepository.deleteById("GER02");
            TestTransaction.flagForCommit();
            TestTransaction.end();
        }
    }

    @Test
    void logAlteracoesRefleteOBloqueioAposAChamada() throws Exception {
        Pessoa pessoa = new Pessoa();
        pessoa.setCodigo("CLIIT007");
        pessoa.setNome("Cliente com Log");
        pessoa.setCpfCnpj("11144477735");
        pessoa.setTipoPessoa(TipoPessoa.FISICA);
        pessoa.setDataCadastro(LocalDate.now());
        pessoaRepository.saveAndFlush(pessoa);

        String token = criarUsuarioEObterToken("GER03", "GERENTE", "SenhaValida@1");

        mockMvc.perform(post("/api/pessoas/CLIIT007/bloquear")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"motivo":"Teste de log"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/pessoas/CLIIT007/log-alteracoes")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].campo").value("statusCadastro"))
                .andExpect(jsonPath("$[0].valorNovo").value("BLOQUEADO_MANUAL"));
    }

    // ---- UsuarioController ----

    @Test
    void alterarPropriaSenhaComSucesso() throws Exception {
        String token = criarUsuarioEObterToken("SENHA01", "VENDEDOR", "SenhaAntiga@1");

        mockMvc.perform(post("/api/usuarios/minha-senha")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"senhaNova":"SenhaNova@2"}
                                """))
                .andExpect(status().isNoContent());

        String hashNovo = usuarioRepository.findById("SENHA01").orElseThrow().getSenhaHash();
        assertThat(passwordEncoder.matches("SenhaNova@2", hashNovo)).isTrue();
        assertThat(historicoSenhaRepository.findByUsuarioCodigoOrderByDataAlteracaoDesc("SENHA01")).hasSize(1);
    }

    @Test
    void alterarPropriaSenhaViolandoPoliticaRetorna422() throws Exception {
        String token = criarUsuarioEObterToken("SENHA02", "VENDEDOR", "SenhaAntiga@1");

        mockMvc.perform(post("/api/usuarios/minha-senha")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"senhaNova":"curta"}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }
}
