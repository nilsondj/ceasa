package br.com.fastshop.gan.normativos.web.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record EncaminharAprovadoresRequest(@NotEmpty List<String> nomesAprovadores, boolean usuarioExcelenciaOperacional) {
}
