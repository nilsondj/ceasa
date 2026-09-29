package br.com.fastshop.gan.trocas.repository;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.trocas.domain.DevolucaoParcial;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Valida {@link DevolucaoParcialRepository#somaDevolvido} — em particular o {@code coalesce} para
 * o caso "nenhuma devolução ainda" (equivalente a {@code SUM(frsdv->dvqte)} do legado retornar
 * nulo em vez de zero quando não há linha), que só uma query real contra um banco vazio exercita.
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@Transactional
class DevolucaoParcialRepositoryIT {

    @Autowired
    private DevolucaoParcialRepository devolucaoParcialRepository;

    private void registrar(String numero, String serie, String filial, String produto, String quantidade) {
        DevolucaoParcial devolucao = new DevolucaoParcial();
        devolucao.setNfVendaNumero(numero);
        devolucao.setNfVendaSerie(serie);
        devolucao.setNfVendaFilial(filial);
        devolucao.setCodigoProduto(produto);
        devolucao.setQuantidade(new BigDecimal(quantidade));
        devolucao.setDataDevolucao(LocalDateTime.now());
        devolucaoParcialRepository.saveAndFlush(devolucao);
    }

    @Test
    void somaDevolvidoRetornaZeroQuandoNaoHaNenhumaDevolucaoRegistrada() {
        assertThat(devolucaoParcialRepository.somaDevolvido("111111", "01", "14", "000000000001"))
                .isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void somaDevolvidoSomaSoAsDevolucoesDaMesmaNfESerieEFilialEProduto() {
        registrar("222222", "01", "14", "000000000002", "1.000");
        registrar("222222", "01", "14", "000000000002", "2.000");
        registrar("222222", "01", "14", "000000000003", "5.000");
        registrar("222222", "02", "14", "000000000002", "9.000");

        assertThat(devolucaoParcialRepository.somaDevolvido("222222", "01", "14", "000000000002"))
                .isEqualByComparingTo("3.000");
    }
}
