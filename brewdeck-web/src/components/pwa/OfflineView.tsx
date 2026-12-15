'use client';

import CloudOffOutlinedIcon from '@mui/icons-material/CloudOffOutlined';
import Button from '@mui/material/Button';
import Stack from '@mui/material/Stack';
import Typography from '@mui/material/Typography';
import { useTranslations } from 'next-intl';

/** What the installed app shows when a page cannot load for lack of network (public/sw.js). */
export function OfflineView() {
  const t = useTranslations('pwa.offline');
  return (
    <Stack spacing={3} sx={{ alignItems: 'flex-start' }}>
      <CloudOffOutlinedIcon color="action" sx={{ fontSize: 40 }} aria-hidden />
      <Typography variant="h4" component="h1">
        {t('title')}
      </Typography>
      <Typography color="text.secondary">{t('body')}</Typography>
      <Button variant="contained" size="large" onClick={() => window.location.reload()}>
        {t('retry')}
      </Button>
    </Stack>
  );
}
