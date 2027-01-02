<div align="center">

# Frostnap

**Congele os apps que você não usa. Ponha o celular para dormir quando a tela apaga.**

[![CI](https://github.com/apollodaniel/frostnap/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/apollodaniel/frostnap/actions/workflows/ci.yml)
[![Licença: GPL-3.0](https://img.shields.io/github/license/apollodaniel/frostnap?color=blue&label=licen%C3%A7a)](LICENSE)
[![Android 12+](https://img.shields.io/badge/Android-12%2B-3ddc84)](docs/install.md)

[English](README.md) · [Instalar](docs/install.md) · [Perguntas frequentes](docs/faq.md) · [Relatar um problema](https://github.com/apollodaniel/frostnap/issues/new/choose)

</div>

O Frostnap é um app Android livre que junta duas tarefas em um lugar só: congelar apps por perfil, como o [Hail](https://github.com/aistra0528/Hail), e forçar o Doze, como o [EnforceDoze](https://github.com/Akylas/EnforceDoze). Com um app só fazendo as duas coisas, elas acontecem na ordem certa e uma não desfaz a outra. Funciona sem root, pelo [Shizuku](https://shizuku.rikka.app/).

> [!IMPORTANT]
> A 0.1.0 é a primeira versão do Frostnap. Guarde uma cópia dos seus ajustes e [relate](https://github.com/apollodaniel/frostnap/issues/new/choose) o que der errado.

<p align="center">
  <img src="fastlane/metadata/android/pt-BR/images/phoneScreenshots/1_home.png" width="220" alt="Tela inicial: Nenhum e três perfis, com um deles escolhido e seus quatro apps congelados">
  <img src="fastlane/metadata/android/pt-BR/images/phoneScreenshots/2_profile.png" width="220" alt="Um perfil com os quatro apps suspensos, e um botão para abrir cada um só desta vez">
  <img src="fastlane/metadata/android/pt-BR/images/phoneScreenshots/3_settings.png" width="220" alt="Ajustes no tema escuro: o Doze, a espera antes dele e o que desliga com a tela">
</p>

## Funções

| Função | Situação |
|---|---|
| Conexão com o Shizuku, com uma verificação que mostra o que falta | Pronta |
| Congelar e descongelar um app | Pronta |
| Perfis: escolher qual grupo de apps fica congelado, cada um com o seu modo, mudando só o que é diferente | Pronta |
| Tela apagada: congelar e depois entrar em Doze profundo | Pronta |
| Apps que escapam do Doze ou ficam em silêncio nele, e estatísticas | Pronta |
| Um perfil que economiza bateria: congela, entra em Doze e desliga os rádios com a tela | Pronta |
| Abrir um app congelado só desta vez, e ele congela de novo depois que você sai | Pronta |
| Atalho rápido, atalhos na tela inicial, gatilhos de carregador e bateria | Pronta |
| Janela diária de atualização: um toque descongela e abre a loja, e depois tudo congela de novo | Pronta |
| Desligar rádios e sensores com a tela e devolver só o que estava ligado | Pronta |
| Importar do Hail e do EnforceDoze | Pronta |
| Iniciar um perfil pelo [Tasker, MacroDroid e Automate](docs/automation.md), só dos apps que você permitir | Pronta |
| Root, como outra escolha ao lado do Shizuku, e ocultar apps com ele | Pronta |
| Dhizuku, ou o Frostnap como dono do dispositivo: congelar apps sem iniciar nada depois de reiniciar | Pronta |

O [roadmap](docs/roadmap.md), em inglês, tem os detalhes de cada um.

## Comparação

|  | Frostnap (objetivo) | Hail | EnforceDoze |
|---|---|---|---|
| Congela apps | Sim, com um modo por perfil | Sim, com um modo para o app todo | Uma lista suspensa durante o Doze |
| Força o Doze | Sim | Não | Sim |
| Janela de atualização para apps congelados | Sim | Não | Não |
| Funciona sem root | Sim, com o Shizuku, o Dhizuku ou como dono do dispositivo | Sim, com Shizuku ou Dhizuku | Em parte, com Shizuku ou ADB |
| Android mais antigo | 12 | 6 | 6 |
| Maduro e em uso hoje | Ainda não | Sim | Sim |

Se você precisa de algo agora, os dois são bons projetos. O [docs/origin.md](docs/origin.md) diz o que o Frostnap aproveita de cada um.

## Privacidade

O Frostnap não tem permissão de internet, então não consegue enviar nada para lugar nenhum. Não tem anúncio, rastreador nem conta. Os seus perfis ficam no celular.

## Como é feito e testado

Cada mudança é testada em 18 emuladores, do Android 12 ao 17, em celular, tablet e dobrável, com o mesmo APK minificado que as pessoas instalam. Testes mais longos rodam toda noite. As versões são geradas e assinadas pelo GitHub Actions, com uma prova de origem que qualquer pessoa pode conferir.

Em inglês: [arquitetura](docs/architecture.md) · [decisões](docs/decisions.md) · [testes](docs/testing.md) · [lançamento](docs/releasing.md)

## Ajuda e sugestões

- Dúvidas e ideias: [Discussions](https://github.com/apollodaniel/frostnap/discussions)
- Algo quebrou: [abra uma issue](https://github.com/apollodaniel/frostnap/issues/new/choose)
- Problema de segurança: [avise em particular](SECURITY.md)

Pode escrever em português. O projeto tem um mantenedor só e não recebe código de outras pessoas por enquanto. O [CONTRIBUTING.md](CONTRIBUTING.md) diz como ajudar.

## Licença e créditos

O Frostnap usa a licença [GPL-3.0](LICENSE). Ele se apoia no trabalho de quem fez o Hail, o EnforceDoze, o ForceDoze e o Shizuku; os detalhes estão em [NOTICE](NOTICE).

Criado por [Apollo Daniel](https://github.com/apollodaniel).
