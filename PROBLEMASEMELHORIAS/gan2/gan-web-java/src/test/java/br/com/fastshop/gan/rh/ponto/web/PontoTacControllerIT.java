package br.com.fastshop.gan.rh.ponto.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.cadastros.domain.Usuario;
import br.com.fastshop.gan.cadastros.repository.UsuarioRepository;
import br.com.fastshop.gan.cadastros.security.JwtService;
import br.com.fastshop.gan.rh.ponto.domain.Afastamento;
import br.com.fastshop.gan.rh.ponto.domain.CargoTac;
import br.com.fastshop.gan.rh.ponto.domain.LiberacaoTac;
import br.com.fastshop.gan.rh.ponto.domain.Marcacao;
import br.com.fastshop.gan.rh.ponto.domain.TipoLiberacaoTac;
import br.com.fastshop.gan.rh.ponto.repository.AfastamentoRepository;
import br.com.fastshop.gan.rh.ponto.repository.CargoTacRepository;
import br.com.fastshop.gan.rh.ponto.repository.LiberacaoTacRepository;
import br.com.fastshop.gan.rh.ponto.repository.MarcacaoRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes de comportamento de negócio para {@code PontoTacController} — verifica a integração
 * HTTP (montagem das consultas aos 5 repositórios, mapeamento de resposta), não redecide a
 * engenharia de regra já coberta pelos testes unitários dedicados de cada serviço
 * ({@code AcessoTacServiceTest}, {@code ConsistenciaPontoServiceTest}, {@code SujeitoTacServiceTest},
 * {@code ImportacaoMarcacaoServiceTest}, {@code LiberacaoHeServiceTest},
 * {@code ExpurgoMarcacaoServiceTest}). Nenhuma das entidades do módulo tem associação, então não
 * há risco do padrão de entidade desanexada.
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@AutoConfigureMockMvc
@Transactional
class PontoTacControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private MarcacaoRepository marcacaoRepository;

    @Autowired
    private LiberacaoTacRepository liberacaoTacRepository;

    @Autowired
    private CargoTacRepository cargoTacRepository;

    @Autowired
    private AfastamentoRepository afastamentoRepository;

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

    @Test
    void verificarAcessoSemExcecaoNaoSujeitoAoTacLiberaIncondicionalmente() throws Exception {
        String token = token("TAC01", "VENDEDOR");

        mockMvc.perform(post("/api/rh/ponto/acesso")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cracha":"90001","filial":"20","data":"2026-06-01","minutoAtualDoDia":600}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.liberado").value(true))
                .andExpect(jsonPath("$.status").value("OK"));
    }

    @Test
    void verificarAcessoComFuncionarioAfastadoBloqueiaComPrioridadeSobrePonto() throws Exception {
        String token = token("TAC02", "VENDEDOR");

        LiberacaoTac excecaoFilial = new LiberacaoTac();
        excecaoFilial.setTipo(TipoLiberacaoTac.TAC);
        excecaoFilial.setFilial("21");
        excecaoFilial.setDataInicio(LocalDate.of(2026, 1, 1));
        excecaoFilial.setLiberaTac(true);
        excecaoFilial.setDataConfig(LocalDateTime.now());
        excecaoFilial.setUsuarioConfig("setup");
        liberacaoTacRepository.saveAndFlush(excecaoFilial);

        CargoTac cargo = new CargoTac("VEND01");
        cargo.setSujeitoTac(true);
        cargoTacRepository.saveAndFlush(cargo);

        Afastamento afastamento = new Afastamento();
        afastamento.setCracha("90002");
        afastamento.setDataInicio(LocalDate.of(2026, 5, 1));
        afastamento.setDataFim(LocalDate.of(2026, 7, 1));
        afastamento.setMotivo("Licenca medica");
        afastamentoRepository.saveAndFlush(afastamento);

        mockMvc.perform(post("/api/rh/ponto/acesso")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cracha":"90002","filial":"21","codigoCargo":"VEND01",
                                 "data":"2026-06-01","minutoAtualDoDia":600}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.liberado").value(false))
                .andExpect(jsonPath("$.mensagemBloqueio", org.hamcrest.Matchers.containsString("afastado")));
    }

    @Test
    void importarMarcacaoInsercaoPersisteDeVerdadeSemDescarte() throws Exception {
        String token = token("TAC03", "VENDEDOR");

        mockMvc.perform(post("/api/rh/ponto/marcacoes/importar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"operacao":"I","cracha":"90003","data":"2026-06-01","hora":480,
                                 "tipo":"E","intervaloDescarteSegundos":60}
                                """))
                .andExpect(status().isNoContent());

        Marcacao relida = marcacaoRepository.findByCrachaAndDataAndHoraAndTipo(
                "90003", LocalDate.of(2026, 6, 1), 480, "E").orElseThrow();
        assertThat(relida.isDescartada()).isFalse();
    }

    @Test
    void importarMarcacaoExclusaoRemoveDeVerdade() throws Exception {
        String token = token("TAC04", "VENDEDOR");
        Marcacao existente = new Marcacao("90004", LocalDate.of(2026, 6, 1), 480, "E");
        marcacaoRepository.saveAndFlush(existente);

        mockMvc.perform(post("/api/rh/ponto/marcacoes/importar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"operacao":"D","cracha":"90004","data":"2026-06-01","hora":480,
                                 "tipo":"E","intervaloDescarteSegundos":60}
                                """))
                .andExpect(status().isNoContent());

        assertThat(marcacaoRepository.findByCrachaAndDataAndHoraAndTipo(
                "90004", LocalDate.of(2026, 6, 1), 480, "E")).isEmpty();
    }

    @Test
    void autoliberarPersisteLiberacaoHexDeVerdade() throws Exception {
        String token = token("TAC05", "VENDEDOR");

        String resposta = mockMvc.perform(post("/api/rh/ponto/liberacoes-he/autoliberar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cracha":"90005","filial":"14","agora":"2026-06-01T18:30:00",
                                 "minutosAdicionais":30}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipo").value("HEX"))
                .andExpect(jsonPath("$.horaInicioMinutos").value(18 * 60 + 30))
                .andExpect(jsonPath("$.horaFimMinutos").value(18 * 60 + 30 + 30))
                .andReturn().getResponse().getContentAsString();
        assertThat(resposta).contains("\"cracha\":\"90005\"");

        assertThat(liberacaoTacRepository.findByTipoAndCracha(TipoLiberacaoTac.HEX, "90005")).hasSize(1);
    }

    @Test
    void liberarPorGerenteComAutorizadoFalseRetorna422() throws Exception {
        String token = token("TAC06", "GERENTE");

        mockMvc.perform(post("/api/rh/ponto/liberacoes-he/gerente")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cracha":"90006","filial":"14","agora":"2026-06-01T20:00:00",
                                 "minutosAdicionais":45,"autorizadoPorGerente":false}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void liberarPorGerenteComAutorizadoTruePersisteDeVerdade() throws Exception {
        String token = token("TAC07", "GERENTE");

        mockMvc.perform(post("/api/rh/ponto/liberacoes-he/gerente")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cracha":"90007","filial":"14","agora":"2026-06-01T20:00:00",
                                 "minutosAdicionais":45,"autorizadoPorGerente":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipo").value("HEX"));

        assertThat(liberacaoTacRepository.findByTipoAndCracha(TipoLiberacaoTac.HEX, "90007")).hasSize(1);
    }

    @Test
    void liberarPorGerenteSemPapelDeGerenteRetorna403() throws Exception {
        String token = token("TAC08", "VENDEDOR");

        mockMvc.perform(post("/api/rh/ponto/liberacoes-he/gerente")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cracha":"90008","filial":"14","agora":"2026-06-01T20:00:00",
                                 "minutosAdicionais":45,"autorizadoPorGerente":true}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void expurgarMarcacoesAntigasRemoveApenasAsComMaisDe30DiasEPersisteDeVerdade() throws Exception {
        String token = token("TAC09", "GERENTE");
        Marcacao antiga = new Marcacao("90009", LocalDate.now().minusDays(40), 480, "E");
        marcacaoRepository.saveAndFlush(antiga);
        Marcacao recente = new Marcacao("90009", LocalDate.now().minusDays(5), 480, "E");
        marcacaoRepository.saveAndFlush(recente);

        mockMvc.perform(post("/api/rh/ponto/marcacoes/expurgo")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(1));

        assertThat(marcacaoRepository.findByCrachaAndDataAndDescartadaFalseOrderByHora(
                "90009", LocalDate.now().minusDays(40))).isEmpty();
        assertThat(marcacaoRepository.findByCrachaAndDataAndDescartadaFalseOrderByHora(
                "90009", LocalDate.now().minusDays(5))).hasSize(1);
    }
}
