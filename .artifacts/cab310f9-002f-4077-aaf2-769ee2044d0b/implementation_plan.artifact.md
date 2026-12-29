# Suporte Total a 32/64 bits (Fix de Instalação)

Este plano visa resolver definitivamente o erro "Não é possível instalar o app" habilitando o suporte para arquiteturas de 32 bits (`armeabi-v7a`) e fazendo o downgrade do motor Python para a versão 3.11, que é a última compatível com esses dispositivos.

## User Review Required

> [!IMPORTANT]
> O usuário já instalou o **Python 3.11** no sistema Fedora Host (`/usr/bin/python3.11`), o que permite que o Android Studio compile o projeto com esta versão específica.

## Proposed Changes

### Configuration

#### [MODIFY] [app/build.gradle.kts](file:///run/media/diego/240GSSD/LabApp/VGetPro/app/build.gradle.kts)
- **versionCode**: Incrementar para `13` para marcar uma nova versão de instalação.
- **ndk / abiFilters**: Adicionar `"armeabi-v7a"` para suportar celulares antigos.
- **chaquopy / buildPython**: Definir para `"/usr/bin/python3.11"`.
- **chaquopy / version**: Definir para `"3.11"`.

---

## Verification Plan

### Automated Tests
- Executar Gradle Sync.
- Executar `./gradlew assembleRelease` para garantir que o APK seja gerado com sucesso para todas as 3 arquiteturas.

### Manual Verification
1. Gerar o APK de Release (`Build > Build APKs`).
2. Enviar o novo APK para o celular que estava dando erro.
3. Validar se a instalação agora ocorre com sucesso.
