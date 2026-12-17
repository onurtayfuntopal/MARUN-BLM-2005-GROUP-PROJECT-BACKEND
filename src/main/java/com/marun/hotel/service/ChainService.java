package com.marun.hotel.service;

import com.marun.hotel.security.Visibility;
import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.hotel.HotelChain;
import com.marun.hotel.persistence.HotelChainRepository;
import com.marun.hotel.security.AccessPolicy;
import com.marun.hotel.security.CurrentUser;
import com.marun.hotel.security.Permission;
import com.marun.hotel.security.Target;
import com.marun.hotel.service.Views.ChainView;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ChainService {

    private final HotelChainRepository chains;
    private final PricingRuleService pricingRules;
    private final Loader load;
    private final AccessPolicy policy;

    public ChainService(HotelChainRepository chains, PricingRuleService pricingRules, Loader load,
                        AccessPolicy policy) {
        this.chains = chains;
        this.pricingRules = pricingRules;
        this.load = load;
        this.policy = policy;
    }

    /** Yalnızca süper admin. Varsayılan fiyat kuralları yeni zincire kopyalanır. */
    public ChainView create(CurrentUser actor, String name) {
        policy.require(actor, Permission.CHAIN_CREATE, Target.system());
        HotelChain chain = new HotelChain(name);
        if (chains.existsByNameIgnoreCase(chain.getName())) {
            throw DomainException.invalid("Bu adla bir zincir zaten var");
        }
        chains.save(chain);
        pricingRules.createDefaults(chain);
        return Views.chain(chain);
    }

    public ChainView rename(CurrentUser actor, UUID chainId, String name) {
        HotelChain chain = load.chain(chainId);
        policy.require(actor, Permission.CHAIN_EDIT, Target.chain(chain.getId()));
        chain.rename(name);
        return Views.chain(chain);
    }

    /** Zinciri satışa kapatma ve açma; yalnızca süper admin. */
    public ChainView setActive(CurrentUser actor, UUID chainId, boolean active) {
        policy.require(actor, Permission.CHAIN_CREATE, Target.system());
        HotelChain chain = load.chain(chainId);
        if (active) {
            chain.activate();
        } else {
            chain.deactivate();
        }
        return Views.chain(chain);
    }

    /** Yönetim listesi: süper admin bütün zincirleri, zincir yöneticisi kendi zincirlerini görür. Pasifler dahil. */
    @Transactional(readOnly = true)
    public List<ChainView> listManaged(CurrentUser actor) {
        Visibility visible = policy.visibility(actor, Permission.CHAIN_EDIT);
        if (visible.isEmpty()) {
            throw new DomainException(DomainException.FORBIDDEN, "Bu işlem için yetkiniz yok");
        }
        List<HotelChain> list = visible.all() ? chains.findAllByOrderByName()
                : chains.findByIdInOrderByName(visible.chainIds());
        return list.stream().map(Views::chain).toList();
    }

    /** Herkese açık: aktif zincirler. */
    @Transactional(readOnly = true)
    public List<ChainView> listActive() {
        return chains.findAll().stream().filter(HotelChain::isActive)
                .sorted(Comparator.comparing(HotelChain::getName)).map(Views::chain).toList();
    }
}
