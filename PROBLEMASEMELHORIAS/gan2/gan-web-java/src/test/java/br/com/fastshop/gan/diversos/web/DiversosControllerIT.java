package br.com.fastshop.gan.diversos.web;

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
import br.com.fastshop.gan.diversos.correio.domain.ObjetoPostal;
import br.com.fastshop.gan.diversos.correio.repository.ObjetoPostalRepository;
import br.com.fastshop.gan.diversos.fabricante.domain.Fabricante;
import br.com.fastshop.gan.diversos.fabricante.repository.FabricanteRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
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
 * Testes de comportamento de negócio para {@code FabricanteController},
 * {@code ObjetoPostalController} e {@code OperadoraCelularController} — nenhuma das entidades
 * ({@code Fabricante}/{@code ObjetoPostal}/{@code OperadoraCelular}) tem qualquer associação, só
 * colunas escalares, então não há risco do padrão de bug de entidade desanexada; a maioria dos
 * casos foca em regra de negócio, sem
 * {@code TestTransaction}. A exceção é
 * {@code reservarRomaneioSemObjetoDisponivelRetorna422ENaoReservaNadaDoRomaneio}, que precisa de
 * {@code TestTransaction} para verificar a atomicidade real de {@code ReservaObjetoPostalService}
 * (rollback de todas as reservas já feitas na mesma chamada quando uma NF do romaneio falha) — sob
 * a {@code @Transactional} de classe, a chamada do controller entraria na mesma transação física
 * do teste, e uma releitura veria o estado mutado em memória mesmo sem rollback físico ainda ter
 * ocorrido.
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@AutoConfigureMockMvc
@Transactional
class DiversosControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private FabricanteRepository fabricanteRepository;

    @Autowired
    private ObjetoPostalRepository objetoPostalRepository;

    @Autowired
    private OperadoraCelularRepository operadoraCelularRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String token(String codigo) {
        Usuario usuario = new Usuario();
        usuario.setCodigo(codigo);
        usuario.setNomeReal("Usuário " + codigo);
        usuario.setSenhaHash(passwordEncoder.encode("Senha@123"));
        usuario.setGrupo("LOGISTICA");
        usuario.setFilial("14");
        usuario.setDesligado(false);
        usuarioRepository.saveAndFlush(usuario);
        return jwtService.gerarToken(codigo);
    }

    // ---- FabricanteController ----

    @Test
    void resolverPorCodigoProdutoComFabricanteCadastradoRetornaNome() throws Exception {
        String token = token("DIV01");
        Fabricante fabricante = new Fabricante();
        fabricante.setCodigo("SG");
        fabricante.setNome("Samsung");
        fabricanteRepository.saveAndFlush(fabricante);

        mockMvc.perform(get("/api/diversos/fabricantes/por-codigo-produto/SG12345")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value("Samsung"));
    }

    @Test
    void resolverPorCodigoProdutoComFabricanteNaoCadastradoRetorna422() throws Exception {
        String token = token("DIV02");

        mockMvc.perform(get("/api/diversos/fabricantes/por-codigo-produto/ZZ99999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity());
    }

    // ---- ObjetoPostalController ----

    @Test
    void cadastrarObjetoNovoRetornaTrueEPersisteDeVerdade() throws Exception {
        String token = token("DIV03");

        mockMvc.perform(post("/api/diversos/objetos-postais")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"numeroSequencial":100001,"filialObjeto":"14","tipo":"S",
                                 "codigoObjeto":"BR123456789","validade":"2027-01-01"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(true));

        ObjetoPostal relido = objetoPostalRepository.findByNumeroSequencialAndFilialObjeto(100001L, "14")
                .orElseThrow();
        assertThat(relido.getCodigoObjeto()).isEqualTo("BR123456789");
        assertThat(relido.disponivel()).isTrue();
    }

    @Test
    void cadastrarObjetoJaExistenteEDisponivelSemValidadeAtualizaValidade() throws Exception {
        String token = token("DIV04");
        ObjetoPostal existente = new ObjetoPostal();
        existente.setNumeroSequencial(100002L);
        existente.setFilialObjeto("14");
        existente.setTipo("S");
        objetoPostalRepository.saveAndFlush(existente);

        mockMvc.perform(post("/api/diversos/objetos-postais")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"numeroSequencial":100002,"filialObjeto":"14","tipo":"S",
                                 "validade":"2027-06-01"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(true));

        ObjetoPostal relido = objetoPostalRepository.findByNumeroSequencialAndFilialObjeto(100002L, "14")
                .orElseThrow();
        assertThat(relido.getValidade()).isEqualTo(java.time.LocalDate.of(2027, 6, 1));
    }

    @Test
    void cadastrarObjetoJaExistenteEJaEmUsoRetornaFalseSemAlterar() throws Exception {
        String token = token("DIV05");
        ObjetoPostal emUso = new ObjetoPostal();
        emUso.setNumeroSequencial(100003L);
        emUso.setFilialObjeto("14");
        emUso.setTipo("S");
        emUso.setNumeroDocumento(555L);
        emUso.setValidade(java.time.LocalDate.of(2026, 1, 1));
        objetoPostalRepository.saveAndFlush(emUso);

        mockMvc.perform(post("/api/diversos/objetos-postais")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"numeroSequencial":100003,"filialObjeto":"14","tipo":"S",
                                 "validade":"2027-06-01"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(false));

        ObjetoPostal relido = objetoPostalRepository.findByNumeroSequencialAndFilialObjeto(100003L, "14")
                .orElseThrow();
        assertThat(relido.getValidade()).isEqualTo(java.time.LocalDate.of(2026, 1, 1));
    }

    @Test
    void reservarRomaneioComObjetoDisponivelReservaOMaisAntigoEPersisteDeVerdade() throws Exception {
        String token = token("DIV06");
        ObjetoPostal maisAntigo = new ObjetoPostal();
        maisAntigo.setNumeroSequencial(200001L);
        maisAntigo.setFilialObjeto("15");
        maisAntigo.setTipo("S");
        objetoPostalRepository.saveAndFlush(maisAntigo);
        ObjetoPostal maisNovo = new ObjetoPostal();
        maisNovo.setNumeroSequencial(200002L);
        maisNovo.setFilialObjeto("15");
        maisNovo.setTipo("S");
        objetoPostalRepository.saveAndFlush(maisNovo);

        String resposta = mockMvc.perform(post("/api/diversos/objetos-postais/reservar-romaneio")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"empresa":1,"filial":"15","romaneio":9001,"data":"2026-07-01",
                                 "itens":[{"tipo":"S","numeroDocumento":700001,"serie":"01",
                                           "peso":1.500,"valor":50.00}]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].numeroSequencial").value(200001))
                .andReturn().getResponse().getContentAsString();

        ObjetoPostal relido = objetoPostalRepository.findByNumeroSequencialAndFilialObjeto(200001L, "15")
                .orElseThrow();
        assertThat(relido.disponivel()).isFalse();
        assertThat(relido.getRomaneio()).isEqualTo(9001L);
        ObjetoPostal aindaDisponivel = objetoPostalRepository.findByNumeroSequencialAndFilialObjeto(200002L, "15")
                .orElseThrow();
        assertThat(aindaDisponivel.disponivel()).isTrue();
    }

    @Test
    void reservarRomaneioSemObjetoDisponivelRetorna422ENaoReservaNadaDoRomaneio() throws Exception {
        String token = token("DIV07");
        ObjetoPostal unicoDisponivel = new ObjetoPostal();
        unicoDisponivel.setNumeroSequencial(200003L);
        unicoDisponivel.setFilialObjeto("16");
        unicoDisponivel.setTipo("S");
        objetoPostalRepository.saveAndFlush(unicoDisponivel);

        // A classe deste teste é @Transactional, o que faria a chamada @Transactional do
        // controller entrar na MESMA transação física do teste — nesse caso, uma exceção só
        // marca a transação como rollback-only, mas o rollback físico só acontece no fim do
        // teste, então uma releitura na mesma transação veria o estado já mutado em memória, não
        // o estado real após rollback. Por isso a chamada HTTP precisa rodar na sua própria
        // transação de verdade (ver TrocaControllerIT/CadastrosControllerIT para o mesmo padrão).
        TestTransaction.flagForCommit();
        TestTransaction.end();
        try {
            mockMvc.perform(post("/api/diversos/objetos-postais/reservar-romaneio")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"empresa":1,"filial":"16","romaneio":9002,"data":"2026-07-01",
                                     "itens":[{"tipo":"S","numeroDocumento":700002,"serie":"01",
                                               "peso":1.000,"valor":30.00},
                                              {"tipo":"E","numeroDocumento":700003,"serie":"01",
                                               "peso":2.000,"valor":60.00}]}
                                    """))
                    .andExpect(status().isUnprocessableEntity());

            TestTransaction.start();
            ObjetoPostal aindaDisponivel = objetoPostalRepository
                    .findByNumeroSequencialAndFilialObjeto(200003L, "16").orElseThrow();
            assertThat(aindaDisponivel.disponivel()).isTrue();
        } finally {
            if (!TestTransaction.isActive()) {
                TestTransaction.start();
            }
            objetoPostalRepository.findByNumeroSequencialAndFilialObjeto(200003L, "16")
                    .ifPresent(objetoPostalRepository::delete);
        }
    }

    @Test
    void cancelarLimpaVinculoDeUsoMasMantemCadastroDisponivel() throws Exception {
        String token = token("DIV08");
        ObjetoPostal emUso = new ObjetoPostal();
        emUso.setNumeroSequencial(300001L);
        emUso.setFilialObjeto("17");
        emUso.setTipo("S");
        emUso.setEmpresa(1);
        emUso.setFilial("17");
        emUso.setNumeroDocumento(800001L);
        emUso.setSerie("01");
        emUso.setRomaneio(9003L);
        long id = objetoPostalRepository.saveAndFlush(emUso).getId();

        mockMvc.perform(post("/api/diversos/objetos-postais/" + id + "/cancelar")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numeroDocumento").value(0));

        ObjetoPostal relido = objetoPostalRepository.findById(id).orElseThrow();
        assertThat(relido.disponivel()).isTrue();
        assertThat(relido.getRomaneio()).isNull();
        assertThat(relido.getNumeroSequencial()).isEqualTo(300001L);
        assertThat(relido.getFilialObjeto()).isEqualTo("17");
    }

    @Test
    void cancelarObjetoInexistenteRetorna422() throws Exception {
        String token = token("DIV09");

        mockMvc.perform(post("/api/diversos/objetos-postais/999999/cancelar")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity());
    }

    // ---- OperadoraCelularController ----

    @Test
    void markdownPosPagoDeOperadoraCadastradaDivideMargemPorCem() throws Exception {
        String token = token("DIV10");
        operadoraCelularRepository.saveAndFlush(
                new OperadoraCelular("VIVO", new java.math.BigDecimal("12.50")));

        String resposta = mockMvc.perform(get("/api/diversos/operadoras-celular/VIVO/markdown-pos-pago")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(new java.math.BigDecimal(resposta)).isEqualByComparingTo("0.1250");
    }

    @Test
    void markdownPosPagoDeOperadoraNaoCadastradaRetorna422() throws Exception {
        String token = token("DIV11");

        mockMvc.perform(get("/api/diversos/operadoras-celular/ZZZZ/markdown-pos-pago")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity());
    }
}
