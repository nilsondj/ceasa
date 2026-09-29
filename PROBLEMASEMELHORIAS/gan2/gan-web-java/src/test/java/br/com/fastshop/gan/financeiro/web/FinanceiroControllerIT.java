package br.com.fastshop.gan.financeiro.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.cadastros.domain.Usuario;
import br.com.fastshop.gan.cadastros.repository.UsuarioRepository;
import br.com.fastshop.gan.cadastros.security.JwtService;
import br.com.fastshop.gan.comissoes.domain.ReguaValor;
import br.com.fastshop.gan.comissoes.repository.ReguaValorRepository;
import br.com.fastshop.gan.financeiro.domain.LiberacaoCredito;
import br.com.fastshop.gan.financeiro.domain.TituloReceber;
import br.com.fastshop.gan.financeiro.repository.LiberacaoCreditoRepository;
import br.com.fastshop.gan.financeiro.repository.TituloReceberRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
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
 * Testes de comportamento de negócio para {@code AlcadaCreditoController} e
 * {@code TituloReceberController} — módulo já confirmado limpo quanto ao padrão de bug de
 * entidade desanexada pela auditoria dedicada (todo mutador salva explicitamente logo depois, e
 * nenhuma das entidades tem associação lazy), então este teste foca em regra de negócio
 * (alçada, elegibilidade/re-liberação, persistência do resultado), não na fronteira de transação —
 * por isso, ao contrário de {@code CadastrosControllerIT}/{@code TrocaControllerIT}, não precisa
 * de {@code TestTransaction}.
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@AutoConfigureMockMvc
@Transactional
class FinanceiroControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private TituloReceberRepository tituloReceberRepository;

    @Autowired
    private LiberacaoCreditoRepository liberacaoCreditoRepository;

    @Autowired
    private ReguaValorRepository reguaValorRepository;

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

    // ---- AlcadaCreditoController ----

    @Test
    void calcularAlcadaComMasterRetornaIrrestrita() throws Exception {
        String token = token("FIN01", "FINANCEIRO");

        mockMvc.perform(post("/api/financeiro/alcada/calcular")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"gerencias":[],"entradasAlcadaRegua":[],"master":true,
                                 "gerenteLojaNaoRegional":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tabelas[0]").value("TT"))
                .andExpect(jsonPath("$.filiais[0]").value("TT"));
    }

    @Test
    void calcularAlcadaComGerenciaAtivaIncluiTabelaEFilialDaGerenciaMaisListaCasamento() throws Exception {
        String token = token("FIN02", "FINANCEIRO");

        mockMvc.perform(post("/api/financeiro/alcada/calcular")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"gerencias":[{"tabela":"10","filial":"14","ativo":true}],
                                 "entradasAlcadaRegua":[],"master":false,
                                 "gerenteLojaNaoRegional":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tabelas", org.hamcrest.Matchers.containsInAnyOrder("10", "LC")))
                .andExpect(jsonPath("$.filiais", org.hamcrest.Matchers.containsInAnyOrder("14")));
    }

    // ---- TituloReceberController ----

    @Test
    void criarTituloComSucessoPersisteDeVerdade() throws Exception {
        String token = token("FIN03", "FINANCEIRO");

        String resposta = mockMvc.perform(post("/api/financeiro/titulos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"empresa":1,"filial":"14","numeroDocumento":"700001","serie":"01",
                                 "tipoDocumento":"VF","codigoCliente":"CLI0080","tabela":"01",
                                 "valor":-200.00,"dataEmissao":"2026-06-01",
                                 "dataVencimento":"2026-07-01"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigoCliente").value("CLI0080"))
                .andReturn().getResponse().getContentAsString();
        long tituloId = objectMapper.readTree(resposta).get("id").asLong();

        TituloReceber salvo = tituloReceberRepository.findById(tituloId).orElseThrow();
        assertThat(salvo.getValor()).isEqualByComparingTo("-200.00");
        assertThat(salvo.isBaixado()).isFalse();
    }

    @Test
    void buscarTituloInexistenteRetorna422() throws Exception {
        String token = token("FIN04", "FINANCEIRO");

        mockMvc.perform(get("/api/financeiro/titulos/999999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity());
    }

    /**
     * {@code CreditoElegibilidadeService#isElegivel} lança {@code RegraNegocioException} se a
     * régua consultada ({@code _NOTADEVCREDITO}/{@code _SERVICOSDEV}/{@code _NFVENDA_CLI}) não
     * tiver nenhum valor cadastrado (fail-fast deliberado de {@code ReguaService}, não um bug —
     * ver Javadoc da classe) — por isso este helper popula {@code _NFVENDA_CLI} com o
     * {@code tipoDocumento} do título antes de testar a liberação, em vez de confiar só no
     * caminho de "re-liberação" (que não evita essa exceção, já que {@code isElegivel} é avaliado
     * primeiro em {@code !isElegivel && !isReLiberacao}). Também cria uma
     * {@link LiberacaoCredito} anterior para provar que a liberação é regravada, não duplicada
     * (`LiberacaoCreditoService#liberar` sempre apaga a anterior antes de criar a nova).
     */
    private TituloReceber criarTituloComLiberacaoExistente(int empresa, String filial, String numeroDocumento,
                                                             String tabela) {
        // isElegivel() consulta as três réguas em cascata (||) e cada uma lança
        // RegraNegocioException se não tiver NENHUM valor cadastrado — precisa das três
        // populadas (mesmo que só _NFVENDA_CLI realmente combine com "VF") para não quebrar
        // antes de chegar à régua que importa.
        reguaValorRepository.saveAndFlush(new ReguaValor("_NOTADEVCREDITO", "XX"));
        reguaValorRepository.saveAndFlush(new ReguaValor("_SERVICOSDEV", "XX"));
        reguaValorRepository.saveAndFlush(new ReguaValor("_NFVENDA_CLI", "VF"));
        TituloReceber titulo = new TituloReceber();
        titulo.setEmpresa(empresa);
        titulo.setFilial(filial);
        titulo.setNumeroDocumento(numeroDocumento);
        titulo.setSerie("01");
        titulo.setTipoDocumento("VF");
        titulo.setCodigoCliente("CLI0081");
        titulo.setTabela(tabela);
        titulo.setValor(new BigDecimal("-350.00"));
        titulo.setDataEmissao(LocalDate.of(2026, 6, 1));
        titulo.setDataVencimento(LocalDate.of(2026, 7, 1));
        TituloReceber salvo = tituloReceberRepository.saveAndFlush(titulo);

        LiberacaoCredito liberacaoAnterior = new LiberacaoCredito();
        liberacaoAnterior.setEmpresa(empresa);
        liberacaoAnterior.setFilial(filial);
        liberacaoAnterior.setNumeroDocumento(numeroDocumento);
        liberacaoAnterior.setSerie("01");
        liberacaoAnterior.setCodigoCliente("CLI0081");
        liberacaoAnterior.setTabela(tabela);
        liberacaoAnterior.setFilialLiberacao(filial);
        liberacaoAnterior.setUsuarioLiberacao("Liberação anterior");
        liberacaoAnterior.setDataLiberacao(LocalDateTime.of(2026, 5, 1, 10, 0));
        liberacaoAnterior.setValor(new BigDecimal("350.00"));
        liberacaoCreditoRepository.saveAndFlush(liberacaoAnterior);

        return salvo;
    }

    @Test
    void liberarCreditoComAlcadaSuficienteRegravaALiberacaoEPersisteDeVerdade() throws Exception {
        TituloReceber titulo = criarTituloComLiberacaoExistente(2, "14", "700002", "01");
        String token = token("FIN05", "FINANCEIRO");

        mockMvc.perform(post("/api/financeiro/titulos/" + titulo.getId() + "/liberar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tabelasAlcada":["01"],"filiaisAlcada":["14"],
                                 "filialLiberacao":"14","usuarioLiberacao":"Fulano de Tal"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usuarioLiberacao").value("Fulano de Tal"));

        LiberacaoCredito relida = liberacaoCreditoRepository
                .findByEmpresaAndFilialAndNumeroDocumentoAndSerie(2, "14", "700002", "01").orElseThrow();
        assertThat(relida.getUsuarioLiberacao()).isEqualTo("Fulano de Tal");
        assertThat(relida.getValor()).isEqualByComparingTo("350.00");
    }

    @Test
    void liberarCreditoSemAlcadaParaATabelaRetorna422() throws Exception {
        TituloReceber titulo = criarTituloComLiberacaoExistente(3, "14", "700003", "01");
        String token = token("FIN06", "FINANCEIRO");

        mockMvc.perform(post("/api/financeiro/titulos/" + titulo.getId() + "/liberar")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tabelasAlcada":["99"],"filiaisAlcada":["14"],
                                 "filialLiberacao":"14","usuarioLiberacao":"Sem Alçada"}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }
}
