package br.com.fastshop.gan.trocas.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.trocas.domain.OrdemColeta;
import br.com.fastshop.gan.trocas.domain.StatusFicha;
import br.com.fastshop.gan.trocas.domain.SubtipoTroca;
import br.com.fastshop.gan.trocas.domain.TipoFicha;
import br.com.fastshop.gan.trocas.domain.Troca;
import br.com.fastshop.gan.trocas.repository.OrdemColetaRepository;
import br.com.fastshop.gan.trocas.repository.TrocaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Valida geração/cancelamento de ORM — equivalente a {@code gera_orm()}/{@code cancela_orm.prg},
 * ver docs-claude/business-rules/04a-nucleo-fluxo-trocas.md.
 */
class OrdemColetaServiceTest {

    private OrdemColetaRepository ordemColetaRepository;
    private TrocaRepository trocaRepository;
    private OrdemColetaService service;

    @BeforeEach
    void setUp() {
        ordemColetaRepository = mock(OrdemColetaRepository.class);
        trocaRepository = mock(TrocaRepository.class);
        when(ordemColetaRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(trocaRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        service = new OrdemColetaService(ordemColetaRepository, trocaRepository);
    }

    private Troca trocaComColeta() {
        Troca troca = new Troca();
        troca.setTipo(TipoFicha.TROCA);
        troca.setSubtipo(SubtipoTroca.TROCA_COM_COLETA);
        troca.setStatus(StatusFicha.EM_PROCESSO);
        return troca;
    }

    @Test
    void subtipoSemColetaNaoGeraOrdem() {
        Troca troca = new Troca();
        troca.setSubtipo(SubtipoTroca.TROCA_ENTREGA_NESTA_UNIDADE);

        assertThatThrownBy(() -> service.gerar(troca, "CLI1", "Rua X, 123", "FastShop", true))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("subtipo com coleta");
    }

    @Test
    void semEnderecoDeColetaNaoGeraOrdem() {
        Troca troca = trocaComColeta();

        assertThatThrownBy(() -> service.gerar(troca, "CLI1", "  ", "FastShop", true))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("endereço de coleta");
    }

    @Test
    void geracaoComSucessoColocaFichaAguardandoColeta() {
        Troca troca = trocaComColeta();

        OrdemColeta ordem = service.gerar(troca, "CLI1", "Rua X, 123", "FastShop", true);

        assertThat(ordem.getCliente()).isEqualTo("CLI1");
        assertThat(troca.getStatus()).isEqualTo(StatusFicha.AGUARDANDO_COLETA);
    }

    @Test
    void cancelamentoDeOrmSemFichaAssociadaENaoCriaFichaOrfa() {
        // Achado 🟡 da Fase 2: o legado (mudança de 24/09/2025) criava uma ficha "órfã"
        // automaticamente quando a ficha não era encontrada. Esta reescrita recusa a operação
        // explicitamente em vez de fabricar um registro vazio.
        OrdemColeta ordem = new OrdemColeta();
        ordem.setTroca(null);

        assertThatThrownBy(() -> service.cancelar(ordem, "usuario.ti"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("sem ficha associada");
    }

    @Test
    void cancelamentoDeOrmDeFichaJaEfetivadaEBloqueado() {
        Troca troca = trocaComColeta();
        troca.setProcessoFinalizado(true);
        OrdemColeta ordem = new OrdemColeta();
        ordem.setTroca(troca);

        assertThatThrownBy(() -> service.cancelar(ordem, "usuario.ti"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("já está efetivada");
    }

    @Test
    void cancelamentoComSucessoLiberaAFicha() {
        Troca troca = trocaComColeta();
        troca.setStatus(StatusFicha.AGUARDANDO_COLETA);
        OrdemColeta ordem = new OrdemColeta();
        ordem.setTroca(troca);

        service.cancelar(ordem, "usuario.ti");

        assertThat(ordem.isCancelada()).isTrue();
        assertThat(ordem.getUsuarioCancelamento()).isEqualTo("usuario.ti");
        assertThat(troca.getStatus()).isEqualTo(StatusFicha.LIBERADA);
    }

    @Test
    void ormJaCanceladaNaoPodeSerCanceladaDeNovo() {
        OrdemColeta ordem = new OrdemColeta();
        ordem.setTroca(trocaComColeta());
        ordem.setCancelada(true);

        assertThatThrownBy(() -> service.cancelar(ordem, "usuario.ti"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("já está cancelada");
    }
}
