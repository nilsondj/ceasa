package br.com.fastshop.gan.estoque.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.estoque.domain.Estoque;
import br.com.fastshop.gan.estoque.domain.MovimentoEstoque;
import br.com.fastshop.gan.estoque.domain.TipoMovimento;
import br.com.fastshop.gan.estoque.repository.MovimentoEstoqueRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class ConciliacaoEstoqueServiceTest {

    private final MovimentoEstoqueRepository movimentoRepository = mock(MovimentoEstoqueRepository.class);
    private final ConciliacaoEstoqueService service = new ConciliacaoEstoqueService(movimentoRepository);

    private MovimentoEstoque movimento(TipoMovimento tipo, String quantidade) {
        MovimentoEstoque m = new MovimentoEstoque();
        m.setTipo(tipo);
        m.setQuantidade(new BigDecimal(quantidade));
        m.setDataMovimento(LocalDateTime.now());
        return m;
    }

    @Test
    void saldoConsistenteNaoAcusaDivergencia() {
        Estoque estoque = new Estoque();
        estoque.setId(1L);
        estoque.setQuantidadeInicial(new BigDecimal("100"));
        estoque.setQuantidadeAtual(new BigDecimal("130"));

        when(movimentoRepository.findByEstoque_IdOrderByDataMovimentoAsc(1L)).thenReturn(List.of(
                movimento(TipoMovimento.ENTRADA, "50"),
                movimento(TipoMovimento.SAIDA, "20")
        ));

        var relatorio = service.conciliar(estoque);

        assertThat(relatorio.divergente()).isFalse();
        assertThat(relatorio.saldoCalculadoDosMovimentos()).isEqualByComparingTo("130");
        assertThat(relatorio.diferenca()).isEqualByComparingTo("0");
    }

    @Test
    void saldoDivergenteEDetectadoSemAutoCorrecao() {
        Estoque estoque = new Estoque();
        estoque.setId(2L);
        estoque.setQuantidadeInicial(BigDecimal.ZERO);
        // Saldo registrado diverge do que os movimentos realmente somam.
        estoque.setQuantidadeAtual(new BigDecimal("999"));

        when(movimentoRepository.findByEstoque_IdOrderByDataMovimentoAsc(2L)).thenReturn(List.of(
                movimento(TipoMovimento.ENTRADA, "10")
        ));

        var relatorio = service.conciliar(estoque);

        assertThat(relatorio.divergente()).isTrue();
        assertThat(relatorio.saldoCalculadoDosMovimentos()).isEqualByComparingTo("10");
        assertThat(relatorio.diferenca()).isEqualByComparingTo("989");
        // A conciliação é só diagnóstica — não deve ter alterado o saldo registrado.
        assertThat(estoque.getQuantidadeAtual()).isEqualByComparingTo("999");
    }
}
