package com.semiheren.lorecaravan.account.internal.service;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.semiheren.lorecaravan.account.internal.repository.UserRepository;
import com.semiheren.lorecaravan.account.internal.mapper.UserMapper;

@ExtendWith(MockitoExtension.class)
class DefaultAccountApiAdjustReputationTest {

    @Mock UserRepository userRepository;
    @Mock UserMapper userMapper;

    @InjectMocks DefaultAccountApi api;

    @Test
    void pozitifDelta_atomikGuncellemeyeIletilir() {
        api.adjustReputation(7L, 3);

        verify(userRepository).addReputation(7L, 3);
    }

    @Test
    void negatifDelta_atomikGuncellemeyeIletilir() {
        api.adjustReputation(7L, -2);

        verify(userRepository).addReputation(7L, -2);
    }

    @Test
    void sifirDelta_veritabaninaGitmez() {
        api.adjustReputation(7L, 0);

        verify(userRepository, never()).addReputation(anyLong(), anyInt());
    }
}
