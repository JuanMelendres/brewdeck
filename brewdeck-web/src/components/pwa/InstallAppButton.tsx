'use client';

import InstallMobileOutlinedIcon from '@mui/icons-material/InstallMobileOutlined';
import Button from '@mui/material/Button';
import Dialog from '@mui/material/Dialog';
import DialogActions from '@mui/material/DialogActions';
import DialogContent from '@mui/material/DialogContent';
import DialogTitle from '@mui/material/DialogTitle';
import ListItemButton from '@mui/material/ListItemButton';
import ListItemIcon from '@mui/material/ListItemIcon';
import ListItemText from '@mui/material/ListItemText';
import Typography from '@mui/material/Typography';
import { useTranslations } from 'next-intl';
import { useState } from 'react';
import { useInstallPrompt } from '@/hooks/useInstallPrompt';

/**
 * "Install app" in the navigation. Chrome, Edge and Android open their install dialog; iPhone and
 * iPad get the Share → Add to Home Screen steps. Hidden inside the installed app and on browsers
 * that cannot install.
 */
export function InstallAppButton({ onDone }: { onDone?: () => void }) {
  const t = useTranslations('pwa.install');
  const { canInstall, isIos, isStandalone, install } = useInstallPrompt();
  const [iosHelpOpen, setIosHelpOpen] = useState(false);

  if (isStandalone || (!canInstall && !isIos)) return null;

  const onClick = () => {
    if (canInstall) {
      void install().finally(() => onDone?.());
    } else {
      setIosHelpOpen(true);
    }
  };

  return (
    <>
      <ListItemButton onClick={onClick}>
        <ListItemIcon>
          <InstallMobileOutlinedIcon fontSize="small" />
        </ListItemIcon>
        <ListItemText primary={t('button')} slotProps={{ primary: { sx: { fontWeight: 500 } } }} />
      </ListItemButton>
      <Dialog open={iosHelpOpen} onClose={() => setIosHelpOpen(false)} aria-labelledby="install-ios-title">
        <DialogTitle id="install-ios-title">{t('iosTitle')}</DialogTitle>
        <DialogContent>
          <Typography component="ol" sx={{ pl: 2.5, m: 0, '& li': { mb: 1 } }}>
            <li>{t('iosStep1')}</li>
            <li>{t('iosStep2')}</li>
            <li>{t('iosStep3')}</li>
          </Typography>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setIosHelpOpen(false)}>{t('close')}</Button>
        </DialogActions>
      </Dialog>
    </>
  );
}
