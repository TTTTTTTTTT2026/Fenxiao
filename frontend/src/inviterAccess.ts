import type { ConsumerLocale } from './shared/catalog'

export const inviterLoadError: Record<ConsumerLocale, string> = {
  zh: '暂时无法读取邀请权限，请刷新页面重试。',
  en: 'Could not load invitation permissions. Refresh the page to try again.',
  id: 'Izin undangan tidak dapat dimuat. Muat ulang halaman untuk mencoba lagi.',
  es: 'No se pudieron cargar los permisos de invitación. Actualiza la página para volver a intentarlo.',
  pt: 'Não foi possível carregar as permissões de convite. Atualize a página e tente novamente.',
}

export const inviterRestrictionNotice: Record<ConsumerLocale, string> = {
  zh: '此账号暂时无法邀请新用户、代绑定或提交预注册。已有记录仍可查看。',
  en: 'This account cannot currently invite new users, bind accounts for others or submit pre-registrations. You can still view existing records.',
  id: 'Akun ini untuk sementara tidak dapat mengundang pengguna baru, menautkan akun orang lain, atau mengajukan prapendaftaran. Riwayat tetap dapat dilihat.',
  es: 'Por ahora, esta cuenta no puede invitar a nuevos usuarios, vincular cuentas de otras personas ni enviar prerregistros. Puedes consultar el historial.',
  pt: 'No momento, esta conta não pode convidar novos usuários, vincular contas de outras pessoas nem enviar pré-cadastros. O histórico continua disponível.',
}
