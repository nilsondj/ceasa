package br.com.fastshop.gan.rh.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.cadastros.domain.Usuario;
import br.com.fastshop.gan.cadastros.repository.UsuarioRepository;
import br.com.fastshop.gan.cadastros.security.JwtService;
import br.com.fastshop.gan.rh.domain.SaldoPontosVendedor;
import br.com.fastshop.gan.rh.repository.SaldoPontosVendedorRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes de comportamento de negócio para {@code PontosVendedorController} —
 * {@code SaldoPontosVendedor} não tem nenhuma associação, então não há risco do padrão de
 * entidade desanexada; foco em regra de negócio (saldo suficiente/insuficiente,
 * criação implícita do extrato), sem {@code TestTransaction}.
 *
 * <p>Serve também de teste de regressão para a correção estrutural documentada na Javadoc de
 * {@code PontosVendedorService}: o legado tinha dois caminhos de débito de pontos, um com gate de
 * saldo incompleto e outro sem gate nenhum, ambos capazes de deixar o saldo negativo — esta
 * reescrita unifica os dois em {@code debitarPontos}, que sempre valida saldo suficiente antes de
 * debitar.
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@AutoConfigureMockMvc
@Transactional
class PontosVendedorControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private SaldoPontosVendedorRepository saldoRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String token(String codigo) {
        Usuario usuario = new Usuario();
        usuario.setCodigo(codigo);
        usuario.setNomeReal("Usuário " + codigo);
        usuario.setSenhaHash(passwordEncoder.encode("Senha@123"));
        usuario.setGrupo("VENDEDOR");
        usuario.setFilial("14");
        usuario.setDesligado(false);
        usuarioRepository.saveAndFlush(usuario);
        return jwtService.gerarToken(codigo);
    }

    @Test
    void buscarSaldoDeVendedorSemExtratoRetornaZeradoSemPersistirNada() throws Exception {
        String token = token("RH01");

        mockMvc.perform(get("/api/rh/pontos-vendedor/VEND001")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigoVendedor").value("VEND001"))
                .andExpect(jsonPath("$.totalGanho").value(0))
                .andExpect(jsonPath("$.totalUsado").value(0));

        assertThat(saldoRepository.findById("VEND001")).isEmpty();
    }

    @Test
    void lancarGanhoComQuantidadePositivaCriaOExtratoEPersisteDeVerdade() throws Exception {
        String token = token("RH02");

        mockMvc.perform(post("/api/rh/pontos-vendedor/VEND002/lancar-ganho")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantidade":150.00}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalGanho").value(150.00));

        SaldoPontosVendedor relido = saldoRepository.findById("VEND002").orElseThrow();
        assertThat(relido.getTotalGanho()).isEqualByComparingTo("150.00");
    }

    @Test
    void lancarGanhoComQuantidadeNegativaRetorna422() throws Exception {
        String token = token("RH03");

        mockMvc.perform(post("/api/rh/pontos-vendedor/VEND003/lancar-ganho")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantidade":-10.00}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void debitarComSaldoSuficientePersisteDeVerdade() throws Exception {
        String token = token("RH04");
        SaldoPontosVendedor saldo = new SaldoPontosVendedor("VEND004");
        saldo.setTotalGanho(new java.math.BigDecimal("200.00"));
        saldoRepository.saveAndFlush(saldo);

        mockMvc.perform(post("/api/rh/pontos-vendedor/VEND004/debitar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantidade":80.00}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUsado").value(80.00));

        SaldoPontosVendedor relido = saldoRepository.findById("VEND004").orElseThrow();
        assertThat(relido.saldoDisponivel()).isEqualByComparingTo("120.00");
    }

    @Test
    void debitarComSaldoInsuficienteRetorna422ENaoAlteraOSaldo() throws Exception {
        String token = token("RH05");
        SaldoPontosVendedor saldo = new SaldoPontosVendedor("VEND005");
        saldo.setTotalGanho(new java.math.BigDecimal("50.00"));
        saldoRepository.saveAndFlush(saldo);

        mockMvc.perform(post("/api/rh/pontos-vendedor/VEND005/debitar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantidade":80.00}
                                """))
                .andExpect(status().isUnprocessableEntity());

        SaldoPontosVendedor relido = saldoRepository.findById("VEND005").orElseThrow();
        assertThat(relido.getTotalUsado()).isEqualByComparingTo("0.00");
    }

    @Test
    void baixarManualmenteEhTratadaComoDebitoComumComMesmoGateDeSaldo() throws Exception {
        String token = token("RH06");
        SaldoPontosVendedor saldo = new SaldoPontosVendedor("VEND006");
        saldo.setTotalGanho(new java.math.BigDecimal("30.00"));
        saldoRepository.saveAndFlush(saldo);

        mockMvc.perform(post("/api/rh/pontos-vendedor/VEND006/baixar-manualmente")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantidade":100.00}
                                """))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(post("/api/rh/pontos-vendedor/VEND006/baixar-manualmente")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantidade":30.00}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUsado").value(30.00));
    }

    @Test
    void debitarComValorZeroRetorna422() throws Exception {
        String token = token("RH07");

        mockMvc.perform(post("/api/rh/pontos-vendedor/VEND007/debitar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantidade":0}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }
}
