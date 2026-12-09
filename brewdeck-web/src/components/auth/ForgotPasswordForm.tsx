'use client';

import { zodResolver } from '@hookform/resolvers/zod';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Link from '@mui/material/Link';
import Stack from '@mui/material/Stack';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import NextLink from 'next/link';
import { useTranslations } from 'next-intl';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useFieldError } from '@/i18n/useFieldError';
import { captchaError, rateLimitMessage } from '@/lib/api/errors';
import { TurnstileWidget } from '@/components/auth/TurnstileWidget';
import { useCaptcha } from '@/hooks/useCaptcha';
import { forgotPassword } from '@/lib/api/auth';
import { forgotPasswordSchema, type ForgotPasswordFormValues } from '@/lib/validation/authSchema';

export function ForgotPasswordForm() {
  const t = useTranslations('auth.forgot');
  const tCaptcha = useTranslations('auth.captcha');
  const captcha = useCaptcha();
  const tc = useTranslations('common');
  const fieldError = useFieldError();
  const [submitted, setSubmitted] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<ForgotPasswordFormValues>({ resolver: zodResolver(forgotPasswordSchema) });

  const onSubmit = handleSubmit(async (values) => {
    setFormError(null);
    try {
      await forgotPassword({ ...values, captchaToken: captcha.token ?? undefined });
      setSubmitted(true);
    } catch (error) {
      const captchaProblem = captchaError(error);
      setFormError(
        captchaProblem ? tCaptcha(captchaProblem) : (rateLimitMessage(error) ?? t('failed')),
      );
    } finally {
      // A Turnstile token works once; a second request needs a fresh challenge either way.
      captcha.reset();
    }
  });

  return (
    <Box component="form" onSubmit={onSubmit}>
      <Typography variant="h4" component="h1">
        {t('title')}
      </Typography>
      <Typography color="text.secondary" sx={{ mt: 0.5, mb: 3 }}>
        {t('subtitle')}
      </Typography>
      <Stack spacing={2.25}>
        {formError ? <Alert severity="error">{formError}</Alert> : null}
        {submitted ? (
          <Alert severity="success">{t('sent')}</Alert>
        ) : null}
        <TextField
          label={tc('email')}
          type="email"
          {...register('email')}
          error={!!errors.email}
          helperText={fieldError(errors.email?.message)}
        />
        {captcha.required && captcha.siteKey ? (
          <TurnstileWidget
            siteKey={captcha.siteKey}
            onToken={captcha.setToken}
            resetSignal={captcha.resetSignal}
          />
        ) : null}
        <Button
          type="submit"
          variant="contained"
          size="large"
          disabled={isSubmitting || !captcha.ready}
        >
          {t('submit')}
        </Button>
        <Typography variant="body2" color="text.secondary" sx={{ textAlign: 'center' }}>
          {t.rich('remembered', {
            link: (chunks) => (
              <Link component={NextLink} href="/login" underline="hover" sx={{ fontWeight: 600 }}>
                {chunks}
              </Link>
            ),
          })}
        </Typography>
      </Stack>
    </Box>
  );
}
