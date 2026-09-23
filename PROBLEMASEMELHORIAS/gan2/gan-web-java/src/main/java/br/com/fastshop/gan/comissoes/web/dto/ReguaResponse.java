package br.com.fastshop.gan.comissoes.web.dto;

import java.util.List;

public record ReguaResponse(String chave, List<String> valores, String concatenado) {
}
