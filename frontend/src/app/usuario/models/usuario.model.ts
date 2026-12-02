export interface Usuario {
  id: string;
  nome: string;
  email: string;
}

export interface AtualizarPerfilRequest {
  nome: string;
  email: string;
  senhaAtual?: string;
  novaSenha?: string;
}
