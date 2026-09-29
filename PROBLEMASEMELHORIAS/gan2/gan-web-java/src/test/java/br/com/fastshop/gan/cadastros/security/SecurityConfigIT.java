package br.com.fastshop.gan.cadastros.security;

import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.cadastros.domain.Usuario;
import br.com.fastshop.gan.cadastros.repository.UsuarioRepository;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Valida a matriz de autorização de {@link SecurityConfig} — 47 controllers e nenhum teste que
 * exercitasse a cadeia de filtros do Spring Security de verdade antes desta leva (só os testes de
 * unidade dos serviços, que não passam pelo {@code SecurityFilterChain}). Cada caso aqui espelha
 * uma regra de {@code requestMatchers(...)} do arquivo, na mesma ordem em que aparecem lá —
 * qualquer alteração acidental de papel/rota em {@code SecurityConfig} quebra este teste.
 *
 * <p>Deliberadamente não testa o corpo/sucesso de negócio de cada endpoint (isso pertence a um
 * teste de controller por módulo, ainda não escrito — ver "Próximos passos sugeridos" no README).
 * A autorização do Spring Security acontece na cadeia de filtros, antes do
 * {@code DispatcherServlet} resolver o método/corpo da requisição — por isso um papel autorizado
 * "passar" aqui é verificado como "não 401 nem 403" (pode legitimamente virar 400/404/405 por
 * corpo vazio ou rota sem esse método), nunca como 200.
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@AutoConfigureMockMvc
@Transactional
class SecurityConfigIT {

    /** Papel autenticado que não aparece em nenhuma regra restrita de {@link SecurityConfig} —
     *  usado como "usuário logado mas sem o papel certo" em todos os casos restritos por papel. */
    private static final String PAPEL_SEM_PERMISSAO = "ESTAGIARIO";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private JwtService jwtService;

    private String tokenPara(String grupo) {
        String codigo = "TESTE_" + grupo;
        if (usuarioRepository.findById(codigo).isEmpty()) {
            Usuario usuario = new Usuario();
            usuario.setCodigo(codigo);
            usuario.setNomeReal("Usuário de teste " + grupo);
            usuario.setSenhaHash("$2a$10$hashDeTesteNaoUsadoParaLoginReal");
            usuario.setGrupo(grupo);
            usuario.setDesligado(false);
            usuarioRepository.saveAndFlush(usuario);
        }
        return jwtService.gerarToken(codigo);
    }

    private static Stream<Arguments> regrasPermitAll() {
        return Stream.of(
                Arguments.of(HttpMethod.POST, "/api/auth/login"),
                Arguments.of(HttpMethod.GET, "/api/cep/01310100"));
    }

    @ParameterizedTest
    @MethodSource("regrasPermitAll")
    void rotaPublicaNaoExigeAutenticacao(HttpMethod metodo, String caminho) throws Exception {
        mockMvc.perform(request(metodo, caminho))
                .andExpect(status().is(not(401)))
                .andExpect(status().is(not(403)));
    }

    private static Stream<Arguments> regrasSoAutenticado() {
        return Stream.of(
                Arguments.of(HttpMethod.GET, "/api/usuarios/minha-senha"),
                Arguments.of(HttpMethod.GET, "/api/rh/ponto/marcacoes"),
                Arguments.of(HttpMethod.GET, "/api/rota-sem-regra-especifica"));
    }

    @ParameterizedTest
    @MethodSource("regrasSoAutenticado")
    void rotaSoExigeAutenticacaoSemPapelEspecifico(HttpMethod metodo, String caminho) throws Exception {
        mockMvc.perform(request(metodo, caminho))
                .andExpect(status().is(401));

        mockMvc.perform(request(metodo, caminho)
                        .header("Authorization", "Bearer " + tokenPara(PAPEL_SEM_PERMISSAO)))
                .andExpect(status().is(not(401)))
                .andExpect(status().is(not(403)));
    }

    private static Stream<Arguments> regrasRestritasPorPapel() {
        return Stream.of(
                Arguments.of(HttpMethod.GET, "/api/pessoas/CLI0001", "VENDEDOR"),
                Arguments.of(HttpMethod.GET, "/api/usuarios/TESTE_ADMIN", "ADMIN"),
                Arguments.of(HttpMethod.POST, "/api/estoque/movimentos", "LOGISTICA"),
                Arguments.of(HttpMethod.POST, "/api/estoque/reservas/1", "GERENTE"),
                Arguments.of(HttpMethod.GET, "/api/estoque/consulta", "VENDEDOR"),
                Arguments.of(HttpMethod.GET, "/api/produtos/97-000000000001", "LOGISTICA"),
                Arguments.of(HttpMethod.POST, "/api/trocas/1/aprovacao", "SAC"),
                Arguments.of(HttpMethod.GET, "/api/trocas/1", "VENDEDOR"),
                Arguments.of(HttpMethod.GET, "/api/catalogo/produtos", "CATALOGO"),
                Arguments.of(HttpMethod.PUT, "/api/comissoes/reguas/_ASSCOML", "GERENTE"),
                Arguments.of(HttpMethod.GET, "/api/comissoes/extrato", "VENDEDOR"),
                Arguments.of(HttpMethod.GET, "/api/financeiro/titulos", "FINANCEIRO"),
                Arguments.of(HttpMethod.GET, "/api/parametros/filiais", "ADMIN"),
                Arguments.of(HttpMethod.GET, "/api/assistencia-tecnica/fichas", "SAC"),
                Arguments.of(HttpMethod.GET, "/api/fiscal-entrada/notas", "GERENTE"),
                Arguments.of(HttpMethod.GET, "/api/fiscal-saida/notas", "GERENTE"),
                Arguments.of(HttpMethod.GET, "/api/normativos/1", "GERENTE"),
                Arguments.of(HttpMethod.GET, "/api/crm/filtros", "GERENTE"),
                Arguments.of(HttpMethod.GET, "/api/rh/pontos-vendedor/saldo", "VENDEDOR"),
                Arguments.of(HttpMethod.POST, "/api/rh/ponto/liberacoes-he/gerente", "GERENTE"),
                Arguments.of(HttpMethod.POST, "/api/rh/ponto/marcacoes/expurgo", "ADMIN"),
                Arguments.of(HttpMethod.GET, "/api/diversos/fabricantes", "LOGISTICA"),
                Arguments.of(HttpMethod.GET, "/api/lista-casamento/fichas-homologacao/1", "CATALOGO"),
                Arguments.of(HttpMethod.GET, "/api/lista-casamento/codigos-barras/1", "CATALOGO"),
                Arguments.of(HttpMethod.GET, "/api/lista-casamento/outros", "VENDEDOR"));
    }

    @ParameterizedTest
    @MethodSource("regrasRestritasPorPapel")
    void rotaRestritaExigePapelEspecifico(HttpMethod metodo, String caminho, String papelAutorizado)
            throws Exception {
        mockMvc.perform(request(metodo, caminho))
                .andExpect(status().is(401));

        mockMvc.perform(request(metodo, caminho)
                        .header("Authorization", "Bearer " + tokenPara(PAPEL_SEM_PERMISSAO)))
                .andExpect(status().is(403));

        mockMvc.perform(request(metodo, caminho)
                        .header("Authorization", "Bearer " + tokenPara(papelAutorizado)))
                .andExpect(status().is(not(401)))
                .andExpect(status().is(not(403)));
    }

    @ParameterizedTest
    @MethodSource("regrasRestritasPorPapel")
    void adminSempreTemAcessoAsRotasRestritasPorPapel(HttpMethod metodo, String caminho, String papelIgnorado)
            throws Exception {
        mockMvc.perform(request(metodo, caminho)
                        .header("Authorization", "Bearer " + tokenPara("ADMIN")))
                .andExpect(status().is(not(401)))
                .andExpect(status().is(not(403)));
    }

    @ParameterizedTest
    @MethodSource("regrasSoAutenticado")
    void tokenInvalidoEquivaleANaoAutenticado(HttpMethod metodo, String caminho) throws Exception {
        mockMvc.perform(request(metodo, caminho)
                        .header("Authorization", "Bearer token-adulterado-invalido"))
                .andExpect(status().is(401));
    }
}
